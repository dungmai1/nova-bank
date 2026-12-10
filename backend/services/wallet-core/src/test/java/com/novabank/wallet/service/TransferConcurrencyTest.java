package com.novabank.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import java.util.UUID;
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
 * Idempotency-Key cannot debit twice, and the outbox carries what the notification consumer needs.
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
