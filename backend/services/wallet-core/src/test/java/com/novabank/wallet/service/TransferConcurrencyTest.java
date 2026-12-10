package com.novabank.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.novabank.wallet.client.FraudClient;
import com.novabank.wallet.client.IdentityClient;
import com.novabank.wallet.domain.Wallet;
import com.novabank.wallet.domain.WalletType;
import com.novabank.wallet.error.ApiException;
import com.novabank.wallet.outbox.OutboxPublisher;
import com.novabank.wallet.repository.WalletRepository;
import com.novabank.wallet.web.dto.TransferDtos.TransferRequest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The tests that matter for money: two concurrent debits cannot overdraw, a replayed
 * Idempotency-Key cannot debit twice, the database itself keeps one transfer per
 * (sender, key), an abandoned reservation can be reclaimed but a slow original
 * still cannot move money twice, and the outbox carries what the notification consumer needs.
 *
 * <p>Runs against a real PostgreSQL container. On machines without Docker the class is skipped;
 * the queries use FOR UPDATE and jsonb, so H2 would not prove anything.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "nova.wallet.demo-seed=false",
                "nova.wallet.outbox.poll-interval-ms=3600000"
        })
@Testcontainers(disabledWithoutDocker = true)
class TransferConcurrencyTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("wallet_db")
            .withUsername("novabank")
            .withPassword("novabank");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @MockitoBean
    IdentityClient identity;
    @MockitoBean
    FraudClient fraud;
    /** Replace the scheduler so the outbox rows stay PENDING for assertions. */
    @MockitoBean
    OutboxPublisher outboxPublisher;

    @Autowired
    TransferService transfers;
    @Autowired
    WalletService walletService;
    @Autowired
    WalletRepository wallets;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    JsonMapper jsonMapper;

    @BeforeEach
    void fraud_passes() {
        when(fraud.evaluate(any())).thenReturn(new FraudClient.FraudEvaluation(
                UUID.randomUUID(), "PASS", 5, List.of()));
    }

    @Test
    void two_concurrent_debits_cannot_overdraw_the_sender() throws Exception {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        String recipientPhone = phone();
        Wallet senderWallet = walletService.internalCredit(sender, new BigDecimal("100.00"), "funding");
        Wallet recipientWallet = walletService.ensurePaymentWallet(recipient);
        stubRecipient(recipient, recipientPhone);
        stubActiveSender(sender);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Object> debit = () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                return transfers.initiate(sender, "Sender", "0900000001", "STANDARD",
                        UUID.randomUUID().toString(), request(recipientPhone, "100.00"));
            } catch (RuntimeException e) {
                return e;
            }
        };
        Future<Object> first = pool.submit(debit);
        Future<Object> second = pool.submit(debit);
        start.countDown();
        Object a = first.get(10, TimeUnit.SECONDS);
        Object b = second.get(10, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertThat(countType(a, b, TransferService.TransferOutcome.class))
                .as("exactly one debit wins the row lock")
                .isEqualTo(1);
        ApiException failure = (ApiException) List.of(a, b).stream()
                .filter(ApiException.class::isInstance)
                .findFirst()
                .orElseThrow();
        assertThat(failure.getCode()).isEqualTo("insufficient_funds");

        assertThat(balance(senderWallet.getId())).isEqualByComparingTo("0.00");
        assertThat(balance(recipientWallet.getId())).isEqualByComparingTo("100.00");
        assertThat(jdbc.queryForObject("""
                select count(*) from ledger_entries
                where transfer_id is not null and wallet_id in (?, ?)
                """, Integer.class, senderWallet.getId(), recipientWallet.getId())).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "select count(*) from outbox_events where payload->>'senderUserId' = ?",
                Integer.class, sender.toString())).isEqualTo(1);
    }

    @Test
    void a_replayed_key_returns_the_receipt_without_moving_money_again() {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        String recipientPhone = phone();
        walletService.internalCredit(sender, new BigDecimal("100.00"), "funding");
        stubRecipient(recipient, recipientPhone);
        stubActiveSender(sender);

        String key = "concurrency-replay-" + UUID.randomUUID();
        TransferService.TransferOutcome first = transfers.initiate(sender, "Sender", "0900000001",
                "STANDARD", key, request(recipientPhone, "25.00"));
        TransferService.TransferOutcome replay = transfers.initiate(sender, "Sender", "0900000001",
                "STANDARD", key, request(recipientPhone, "25.00"));

        assertThat(replay.replay()).isTrue();
        assertThat(replay.response().id()).isEqualTo(first.response().id());
        assertThat(balance(walletId(sender))).isEqualByComparingTo("75.00");
        assertThat(jdbc.queryForObject("""
                select count(*) from ledger_entries
                where transfer_id = (select id from transfers where sender_user_id = ?)
                """, Integer.class, sender)).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "select count(*) from outbox_events where payload->>'senderUserId' = ?",
                Integer.class, sender.toString())).isEqualTo(1);
    }

    @Test
    void outbox_carries_the_display_fields_for_notifications() throws Exception {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        String recipientPhone = phone();
        walletService.internalCredit(sender, new BigDecimal("100.00"), "funding");
        stubRecipient(recipient, recipientPhone);
        stubActiveSender(sender);

        transfers.initiate(sender, "Nguyễn Văn Nam", "0900000001", "GOLD",
                "outbox-" + UUID.randomUUID(), request(recipientPhone, "10.00"));

        String payload = jdbc.queryForObject(
                "select payload from outbox_events where payload->>'senderUserId' = ?",
                String.class, sender.toString());
        JsonNode event = jsonMapper.readTree(payload);

        assertThat(event.get("schemaVersion").asInt()).isEqualTo(1);
        assertThat(event.get("senderName").asText()).isEqualTo("Nguyễn Văn Nam");
        assertThat(event.get("recipientName").asText()).isEqualTo("Recipient");
        assertThat(event.get("senderTransactionId").asText()).isNotBlank();
        assertThat(event.get("recipientTransactionId").asText()).isNotBlank();
        assertThat(event.get("amount").asText()).isEqualTo("10.00");

        // Contract: same keys as the shared fixture the consumer is tested against.
        JsonNode fixture = jsonMapper.readTree(java.nio.file.Files.readString(java.nio.file.Path.of(
                System.getProperty("basedir", "."), "../../contracts/wallet.transfer-completed.v1.json")));
        assertThat(event.propertyNames()).containsExactlyInAnyOrderElementsOf(fixture.propertyNames());
    }

    @Test
    void a_suspended_sender_moves_no_money_and_the_key_ends_failed() {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        String recipientPhone = phone();
        Wallet senderWallet = walletService.internalCredit(sender, new BigDecimal("100.00"), "funding");
        stubRecipient(recipient, recipientPhone);
        when(identity.byId(sender)).thenReturn(new IdentityClient.IdentityUser(
                sender, "0900000001", "Sender", "SUSPENDED", "STANDARD", "VERIFIED", Instant.now()));

        String key = "suspended-sender-" + UUID.randomUUID();
        assertThatThrownBy(() -> transfers.initiate(sender, "Sender", "0900000001", "STANDARD", key,
                request(recipientPhone, "25.00")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(403);
                    assertThat(ex.getCode()).isEqualTo("sender_inactive");
                    assertThat(ex.isRetryable()).isFalse();
                });

        assertThat(balance(senderWallet.getId())).isEqualByComparingTo("100.00");
        assertThat(jdbc.queryForObject("select count(*) from transfers where sender_user_id = ?",
                Integer.class, sender)).isZero();
        Map<String, Object> row = jdbc.queryForMap(
                "select state, failure_code, retryable from idempotency_keys where user_id = ? and idem_key = ?",
                sender, key);
        assertThat(row.get("state")).isEqualTo("FAILED");
        assertThat(row.get("failure_code")).isEqualTo("sender_inactive");
        assertThat(row.get("retryable")).isEqualTo(false);
    }

    @Test
    void an_abandoned_reservation_is_reclaimed_and_the_retry_completes() {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        String recipientPhone = phone();
        Wallet senderWallet = walletService.internalCredit(sender, new BigDecimal("100.00"), "funding");
        stubRecipient(recipient, recipientPhone);
        stubActiveSender(sender);
        String hash = requestHashOf(sender, "hash-probe-" + UUID.randomUUID(), recipientPhone);

        String key = "abandoned-" + UUID.randomUUID();
        seedReserved(sender, key, hash, Duration.ofMinutes(10));

        TransferService.TransferOutcome outcome = transfers.initiate(sender, "Sender", "0900000001",
                "STANDARD", key, request(recipientPhone, "25.00"));

        assertThat(outcome.replay()).isFalse();
        assertThat(balance(senderWallet.getId())).isEqualByComparingTo("50.00");
        assertThat(jdbc.queryForObject("select count(*) from transfers where sender_user_id = ?",
                Integer.class, sender)).isEqualTo(2);
        assertThat(state(sender, key)).isEqualTo("COMPLETED");
    }

    @Test
    void a_fresh_reservation_still_answers_request_in_progress() {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        String recipientPhone = phone();
        Wallet senderWallet = walletService.internalCredit(sender, new BigDecimal("100.00"), "funding");
        stubRecipient(recipient, recipientPhone);
        stubActiveSender(sender);
        String hash = requestHashOf(sender, "hash-probe-" + UUID.randomUUID(), recipientPhone);

        String key = "fresh-" + UUID.randomUUID();
        seedReserved(sender, key, hash, Duration.ZERO);

        assertThatThrownBy(() -> transfers.initiate(sender, "Sender", "0900000001", "STANDARD", key,
                request(recipientPhone, "25.00")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("request_in_progress");
                });

        assertThat(balance(senderWallet.getId())).isEqualByComparingTo("75.00");
        assertThat(jdbc.queryForObject("select count(*) from transfers where sender_user_id = ?",
                Integer.class, sender)).isEqualTo(1);
        assertThat(state(sender, key)).isEqualTo("RESERVED");
    }

    @Test
    void a_slow_original_cannot_move_money_after_its_key_was_reclaimed() throws Exception {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        String recipientPhone = phone();
        Wallet senderWallet = walletService.internalCredit(sender, new BigDecimal("100.00"), "funding");
        stubRecipient(recipient, recipientPhone);
        stubActiveSender(sender);

        CountDownLatch inFraud = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        when(fraud.evaluate(any())).thenAnswer(invocation -> {
            if (calls.incrementAndGet() == 1) {
                inFraud.countDown();
                release.await(10, TimeUnit.SECONDS);
            }
            return new FraudClient.FraudEvaluation(UUID.randomUUID(), "PASS", 5, List.of());
        });

        String key = "fenced-" + UUID.randomUUID();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        Future<Object> original = pool.submit(() -> {
            try {
                return transfers.initiate(sender, "Sender", "0900000001", "STANDARD", key,
                        request(recipientPhone, "25.00"));
            } catch (RuntimeException e) {
                return e;
            }
        });
        assertThat(inFraud.await(10, TimeUnit.SECONDS)).isTrue();

        // The original request is alive but slow; its reservation is older than the threshold.
        jdbc.update("""
                update idempotency_keys set updated_at = now() - interval '10 minutes'
                where user_id = ? and idem_key = ?
                """, sender, key);

        TransferService.TransferOutcome reclaimer = transfers.initiate(sender, "Sender", "0900000001",
                "STANDARD", key, request(recipientPhone, "25.00"));
        assertThat(reclaimer.replay()).isFalse();

        release.countDown();
        Object slow = original.get(10, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertThat(slow).isInstanceOfSatisfying(ApiException.class, ex -> {
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(ex.getCode()).isEqualTo("request_in_progress");
        });
        assertThat(jdbc.queryForObject("select count(*) from transfers where sender_user_id = ?",
                Integer.class, sender)).isEqualTo(1);
        assertThat(balance(senderWallet.getId())).isEqualByComparingTo("75.00");
        assertThat(jdbc.queryForObject(
                "select count(*) from ledger_entries where wallet_id = ? and direction = 'DEBIT'",
                Integer.class, senderWallet.getId())).isEqualTo(1);
        assertThat(state(sender, key)).isEqualTo("COMPLETED");
    }

    /** Runs one real transfer so the seeded row carries exactly the hash the service computes. */
    @Test
    void fraud_score_and_reasons_are_kept_with_the_transfer() {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        String recipientPhone = phone();
        walletService.internalCredit(sender, new BigDecimal("100.00"), "funding");
        stubRecipient(recipient, recipientPhone);
        stubActiveSender(sender);
        when(fraud.evaluate(any())).thenReturn(new FraudClient.FraudEvaluation(
                UUID.randomUUID(), "FLAG", 65,
                List.of(new FraudClient.Reason("high_amount", "Amount above the manual-review threshold", 40),
                        new FraudClient.Reason("new_recipient_high_amount",
                                "High-value transfer to a first-time recipient", 25))));

        transfers.initiate(sender, "Sender", "0900000001", "STANDARD",
                "fraud-evidence-" + UUID.randomUUID(), request(recipientPhone, "25.00"));

        // Read straight from the transfer row: the explanation must not depend on the fraud
        // service's in-memory evaluations still being there.
        Map<String, Object> row = jdbc.queryForMap("""
                select flagged, fraud_decision, fraud_score, fraud_reasons::text as fraud_reasons
                from transfers where sender_user_id = ?
                """, sender);
        assertThat(row.get("flagged")).isEqualTo(true);
        assertThat(row.get("fraud_decision")).isEqualTo("FLAG");
        assertThat(row.get("fraud_score")).isEqualTo(65);
        JsonNode reasons = jsonMapper.readTree((String) row.get("fraud_reasons"));
        assertThat(reasons.size()).isEqualTo(2);
        assertThat(reasons.get(0).get("code").asText()).isEqualTo("high_amount");
        assertThat(reasons.get(1).get("code").asText()).isEqualTo("new_recipient_high_amount");
    }

    @Test
    void a_sub_second_reclaim_threshold_is_not_rounded_down_to_whole_seconds() {
        // 10.9 s threshold: a 10.1 s old reservation is younger than it, so no reclaim. A threshold
        // truncated to 10 s would take the row over.
        UUID user = UUID.randomUUID();
        IdempotencyStore store = new IdempotencyStore(jdbc, Duration.ofMillis(10_900));
        seedReserved(user, "young", "hash", Duration.ofMillis(10_100));
        seedReserved(user, "old", "hash", Duration.ofMillis(12_000));

        assertThat(store.reclaim(user, "young")).isEmpty();
        assertThat(store.reclaim(user, "old")).isPresent();
    }

    @Test
    void the_database_refuses_two_transfers_for_one_sender_and_key() {
        UUID sender = UUID.randomUUID();
        Wallet senderWallet = walletService.internalCredit(sender, new BigDecimal("100.00"), "funding");
        Wallet recipientWallet = walletService.ensurePaymentWallet(UUID.randomUUID());
        String key = "database-unique-" + UUID.randomUUID();

        insertTransfer(sender, key, senderWallet.getId(), recipientWallet.getId());
        assertThatThrownBy(() -> insertTransfer(sender, key, senderWallet.getId(), recipientWallet.getId()))
                .isInstanceOf(DuplicateKeyException.class);

        // CONCURRENTLY can leave an index that exists but enforces nothing (indisvalid = false),
        // so read through pg_index instead of trusting the name in pg_indexes.
        List<Map<String, Object>> index = jdbc.queryForList("""
                select i.indisunique, i.indisvalid, i.indisready
                from pg_index i join pg_class c on c.oid = i.indexrelid
                where c.relname = 'ux_transfers_sender_idempotency'
                """);
        assertThat(index).hasSize(1);
        assertThat(index.get(0))
                .containsEntry("indisunique", true)
                .containsEntry("indisvalid", true)
                .containsEntry("indisready", true);
    }

    @Test
    void a_failed_retryable_key_reopens_only_after_its_cool_down() {
        UUID user = UUID.randomUUID();
        IdempotencyStore store = new IdempotencyStore(jdbc, Duration.ofMinutes(5));

        UUID cooling = seedFailed(user, "cooling", Duration.ofSeconds(29));
        assertThat(store.reopen(user, "cooling"))
                .as("inside the cool-down the retry must get the replayed failure back")
                .isEmpty();
        Map<String, Object> unchanged = jdbc.queryForMap(
                "select state, retryable, fence_token from idempotency_keys where user_id = ? and idem_key = ?",
                user, "cooling");
        assertThat(unchanged.get("state")).isEqualTo("FAILED");
        assertThat(unchanged.get("retryable")).isEqualTo(true);
        assertThat(unchanged.get("fence_token")).isEqualTo(cooling);

        UUID cooled = seedFailed(user, "cooled", Duration.ofSeconds(31));
        UUID reopened = store.reopen(user, "cooled").orElseThrow();
        assertThat(reopened).as("a new fence token for the retrying request").isNotEqualTo(cooled);
        Map<String, Object> row = jdbc.queryForMap(
                "select state, retryable, failure_code, fence_token from idempotency_keys"
                        + " where user_id = ? and idem_key = ?", user, "cooled");
        assertThat(row.get("state")).isEqualTo("RESERVED");
        assertThat(row.get("retryable")).isEqualTo(false);
        assertThat(row.get("failure_code")).isNull();
        assertThat(row.get("fence_token")).isEqualTo(reopened);
    }

    @Test
    void the_cool_down_is_judged_on_the_row_in_the_database_not_on_an_earlier_read() {
        UUID user = UUID.randomUUID();
        IdempotencyStore store = new IdempotencyStore(jdbc, Duration.ofMinutes(5));
        seedFailed(user, "refreshed", Duration.ofSeconds(45));

        // A snapshot that says "old" by any clock; the row itself is then retried and refreshes.
        IdempotencyStore.Row snapshot = store.find(user, "refreshed").orElseThrow();
        assertThat(Duration.between(snapshot.updatedAt(), Instant.now())).isGreaterThan(Duration.ofSeconds(30));
        jdbc.update("""
                update idempotency_keys set updated_at = now() where user_id = ? and idem_key = ?
                """, user, "refreshed");

        assertThat(store.reopen(user, "refreshed"))
                .as("the cool-down runs against updated_at as it is now, not against the read")
                .isEmpty();
        assertThat(state(user, "refreshed")).isEqualTo("FAILED");
    }

    private String requestHashOf(UUID sender, String key, String recipientPhone) {
        transfers.initiate(sender, "Sender", "0900000001", "STANDARD", key,
                request(recipientPhone, "25.00"));
        return jdbc.queryForObject(
                "select request_hash from idempotency_keys where user_id = ? and idem_key = ?",
                String.class, sender, key);
    }

    /** A second transfers row for the same (sender, key) must be impossible, not merely unused. */
    private void insertTransfer(UUID sender, String key, UUID senderWalletId, UUID recipientWalletId) {
        jdbc.update("""
                insert into transfers
                    (id, reference, idempotency_key, request_hash, sender_user_id, sender_name,
                     sender_phone, sender_wallet_id, recipient_user_id, recipient_name,
                     recipient_phone, recipient_wallet_id, amount, currency, status,
                     created_at, completed_at)
                values (?, ?, ?, 'hash', ?, 'Sender', '0900000001', ?, ?, 'Recipient', '0909000000', ?,
                        25.00, 'VND', 'COMPLETED', now(), now())
                """,
                UUID.randomUUID(), "TRF" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                key, sender, senderWalletId, UUID.randomUUID(), recipientWalletId);
    }

    /** A FAILED row that a retry may reopen, aged on the database clock so the JVM clock is not
     * what decides it. Returns the fence token the failed attempt held. */
    private UUID seedFailed(UUID user, String key, Duration age) {
        UUID fence = UUID.randomUUID();
        double seconds = age.toMillis() / 1000.0;
        jdbc.update("""
                insert into idempotency_keys
                    (user_id, idem_key, request_hash, state, retryable, response_status, failure_code,
                     failure_detail, fence_token, created_at, updated_at)
                values (?, ?, 'hash', 'FAILED', true, 503, 'fraud_unavailable', 'down', ?,
                        now() - make_interval(secs => ?), now() - make_interval(secs => ?))
                """, user, key, fence, seconds, seconds);
        return fence;
    }

    private void seedReserved(UUID sender, String key, String requestHash, Duration age) {
        double seconds = age.toMillis() / 1000.0;
        jdbc.update("""
                insert into idempotency_keys
                    (user_id, idem_key, request_hash, state, retryable, created_at, updated_at)
                values (?, ?, ?, 'RESERVED', false, now() - make_interval(secs => ?),
                        now() - make_interval(secs => ?))
                """, sender, key, requestHash, seconds, seconds);
    }

    private String state(UUID sender, String key) {
        return jdbc.queryForObject(
                "select state from idempotency_keys where user_id = ? and idem_key = ?",
                String.class, sender, key);
    }

    private void stubRecipient(UUID recipient, String phone) {
        when(identity.byPhone(phone)).thenReturn(new IdentityClient.IdentityUser(
                recipient, phone, "Recipient", "ACTIVE", "STANDARD", "VERIFIED", Instant.now()));
    }

    private void stubActiveSender(UUID sender) {
        when(identity.byId(sender)).thenReturn(new IdentityClient.IdentityUser(
                sender, "0900000001", "Sender", "ACTIVE", "STANDARD", "VERIFIED", Instant.now()));
    }

    private static TransferRequest request(String phone, String amount) {
        return new TransferRequest(phone, new BigDecimal(amount), "VND", "concurrency");
    }

    private UUID walletId(UUID userId) {
        return wallets.findByUserIdAndCurrencyAndType(userId, "VND", WalletType.PAYMENT)
                .orElseThrow()
                .getId();
    }

    private BigDecimal balance(UUID walletId) {
        return wallets.findById(walletId).orElseThrow().getBalance();
    }

    private static String phone() {
        return "0909" + String.format("%06d", (int) (Math.random() * 1_000_000));
    }

    private static long countType(Object a, Object b, Class<?> type) {
        return List.of(a, b).stream().filter(type::isInstance).count();
    }
}
