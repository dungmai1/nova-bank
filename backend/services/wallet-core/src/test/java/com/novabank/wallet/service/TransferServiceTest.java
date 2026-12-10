package com.novabank.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.novabank.wallet.client.FraudClient;
import com.novabank.wallet.client.IdentityClient;
import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.domain.Transfer;
import com.novabank.wallet.domain.TransferStatus;
import com.novabank.wallet.domain.Wallet;
import com.novabank.wallet.domain.WalletType;
import com.novabank.wallet.error.ApiException;
import com.novabank.wallet.repository.LedgerEntryRepository;
import com.novabank.wallet.repository.TransferRepository;
import com.novabank.wallet.web.dto.TransferDtos.TransferRequest;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    private static final UUID SENDER = UUID.fromString("11111111-1111-4111-8111-000000000001");
    private static final UUID RECIPIENT = UUID.fromString("11111111-1111-4111-8111-000000000002");
    private static final String KEY = "idem-key-1";

    @Mock
    WalletService walletService;
    @Mock
    TransferExecutor executor;
    @Mock
    IdempotencyStore idempotency;
    @Mock
    IdentityClient identity;
    @Mock
    FraudClient fraud;
    @Mock
    TransferRepository transfers;
    @Mock
    LedgerEntryRepository ledgerEntries;

    TransferService service;
    WalletProperties properties;
    Wallet senderWallet;
    Wallet recipientWallet;
    TransferRequest request;

    @BeforeEach
    void setUp() {
        properties = new WalletProperties("internal", "gateway", "http://identity", "http://fraud",
                "VND", new BigDecimal("50000000"), new BigDecimal("500000000"), false, false,
                "wallet.transfer-completed.v1");
        service = new TransferService(walletService, executor, idempotency, identity, fraud, transfers,
                ledgerEntries, properties);
        senderWallet = new Wallet(UUID.randomUUID(), SENDER, "VND", WalletType.PAYMENT,
                "Tài khoản thanh toán", new BigDecimal("100000000"), Instant.now().minus(400, ChronoUnit.DAYS));
        recipientWallet = new Wallet(UUID.randomUUID(), RECIPIENT, "VND", WalletType.PAYMENT,
                "Tài khoản thanh toán", BigDecimal.ZERO, Instant.now());
        request = new TransferRequest("0901000002", new BigDecimal("5000000"), "VND", "E2E test");
    }

    @Test
    void executes_a_pass_transfer_and_stores_a_201() {
        when(idempotency.reserve(eq(SENDER), eq(KEY), anyString()))
                .thenReturn(new IdempotencyStore.Reservation(true,
                        row(SENDER, KEY, hash(request), "RESERVED", null, null, null, null, false)));
        when(identity.byPhone("0901000002")).thenReturn(recipient());
        when(identity.byId(SENDER)).thenReturn(sender("ACTIVE"));
        when(walletService.ensurePaymentWallet(SENDER)).thenReturn(senderWallet);
        when(walletService.ensurePaymentWallet(RECIPIENT)).thenReturn(recipientWallet);
        when(transfers.countBySenderUserIdAndCreatedAtAfter(eq(SENDER), any())).thenReturn(0L);
        when(transfers.countDistinctRecipientsAfter(eq(SENDER), any())).thenReturn(0L);
        when(transfers.existsCompletedBetween(SENDER, RECIPIENT)).thenReturn(true);
        when(fraud.evaluate(any())).thenReturn(pass());
        Transfer transfer = transfer();
        when(executor.execute(any())).thenReturn(new TransferExecutor.Result(transfer, 77L));

        var outcome = service.initiate(SENDER, "Nguyễn Văn Nam", "0901000001", "GOLD", KEY, request);

        assertThat(outcome.replay()).isFalse();
        assertThat(outcome.response().id()).isEqualTo(transfer.getId());
        assertThat(outcome.response().direction()).isEqualTo("OUTGOING");
        assertThat(outcome.response().transactionId()).isEqualTo("77");
        verify(executor).execute(any());
    }

    @Test
    void replays_a_completed_transfer_without_moving_money_again() {
        Transfer transfer = transfer();
        when(idempotency.reserve(eq(SENDER), eq(KEY), anyString()))
                .thenReturn(new IdempotencyStore.Reservation(false,
                        row(SENDER, KEY, hash(request), "COMPLETED", transfer.getId(), 201, null, null, false)));
        when(transfers.findById(transfer.getId())).thenReturn(Optional.of(transfer));
        when(ledgerEntries.findByTransferIdAndWalletId(transfer.getId(), transfer.getSenderWalletId()))
                .thenReturn(Optional.empty());

        var outcome = service.initiate(SENDER, "Nguyễn Văn Nam", "0901000001", "GOLD", KEY, request);

        assertThat(outcome.replay()).isTrue();
        assertThat(outcome.response().reference()).isEqualTo(transfer.getReference());
        verify(executor, never()).execute(any());
        verify(idempotency, never()).fail(any(), anyString(), anyInt(), anyString(), anyString(),
                org.mockito.ArgumentMatchers.anyBoolean(), any());
    }

    @Test
    void rejects_reuse_of_a_key_with_a_different_payload() {
        when(idempotency.reserve(eq(SENDER), eq(KEY), anyString()))
                .thenReturn(new IdempotencyStore.Reservation(false,
                        row(SENDER, KEY, "different", "COMPLETED", null, 201, null, null, false)));

        assertThatThrownBy(() -> service.initiate(SENDER, "Nam", "0901000001", "GOLD", KEY, request))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("idempotency_key_reused");
                });
        verify(executor, never()).execute(any());
    }

    @Test
    void rejects_a_suspended_sender_without_moving_money() {
        when(idempotency.reserve(eq(SENDER), eq(KEY), anyString()))
                .thenReturn(new IdempotencyStore.Reservation(true,
                        row(SENDER, KEY, hash(request), "RESERVED", null, null, null, null, false)));
        when(identity.byPhone("0901000002")).thenReturn(recipient());
        when(identity.byId(SENDER)).thenReturn(sender("SUSPENDED"));

        assertThatThrownBy(() -> service.initiate(SENDER, "Nam", "0901000001", "GOLD", KEY, request))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("sender_inactive");
                    assertThat(ex.isRetryable()).isFalse();
                });
        verify(walletService, never()).ensurePaymentWallet(any());
        verify(fraud, never()).evaluate(any());
        verify(executor, never()).execute(any());
        verify(idempotency).fail(eq(SENDER), eq(KEY), eq(403), eq("sender_inactive"), anyString(), eq(false), any());
    }

    @Test
    void rejects_a_sender_identity_no_longer_knows() {
        when(idempotency.reserve(eq(SENDER), eq(KEY), anyString()))
                .thenReturn(new IdempotencyStore.Reservation(true,
                        row(SENDER, KEY, hash(request), "RESERVED", null, null, null, null, false)));
        when(identity.byPhone("0901000002")).thenReturn(recipient());
        when(identity.byId(SENDER)).thenThrow(ApiException.unprocessable("recipient_not_found", "User no longer exists"));

        assertThatThrownBy(() -> service.initiate(SENDER, "Nam", "0901000001", "GOLD", KEY, request))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("sender_inactive");
                });
        verify(executor, never()).execute(any());
    }

    @Test
    void stores_no_fraud_evidence_when_fraud_is_unavailable_and_fail_open() {
        WalletProperties failOpen = new WalletProperties("internal", "gateway", "http://identity",
                "http://fraud", "VND", new BigDecimal("50000000"), new BigDecimal("500000000"),
                true, false, "wallet.transfer-completed.v1");
        TransferService openService = new TransferService(walletService, executor, idempotency, identity,
                fraud, transfers, ledgerEntries, failOpen);
        when(idempotency.reserve(eq(SENDER), eq(KEY), anyString()))
                .thenReturn(new IdempotencyStore.Reservation(true,
                        row(SENDER, KEY, hash(request), "RESERVED", null, null, null, null, false)));
        when(identity.byPhone("0901000002")).thenReturn(recipient());
        when(identity.byId(SENDER)).thenReturn(sender("ACTIVE"));
        when(walletService.ensurePaymentWallet(SENDER)).thenReturn(senderWallet);
        when(walletService.ensurePaymentWallet(RECIPIENT)).thenReturn(recipientWallet);
        when(transfers.countBySenderUserIdAndCreatedAtAfter(eq(SENDER), any())).thenReturn(0L);
        when(transfers.countDistinctRecipientsAfter(eq(SENDER), any())).thenReturn(0L);
        when(transfers.existsCompletedBetween(SENDER, RECIPIENT)).thenReturn(true);
        when(fraud.evaluate(any())).thenThrow(ApiException.unavailable("fraud_unavailable", "down"));
        when(executor.execute(any())).thenReturn(new TransferExecutor.Result(transfer(), 77L));

        openService.initiate(SENDER, "Nguyễn Văn Nam", "0901000001", "GOLD", KEY, request);

        ArgumentCaptor<TransferExecutor.Command> command =
                ArgumentCaptor.forClass(TransferExecutor.Command.class);
        verify(executor).execute(command.capture());
        assertThat(command.getValue().fraudDecision()).isEqualTo("UNAVAILABLE");
        assertThat(command.getValue().flagged()).isTrue();
        assertThat(command.getValue().fraudScore()).isNull();
        assertThat(command.getValue().fraudReasons()).isNull();
    }

    @Test
    void blocks_the_transfer_when_fraud_returns_block() {
        when(idempotency.reserve(eq(SENDER), eq(KEY), anyString()))
                .thenReturn(new IdempotencyStore.Reservation(true,
                        row(SENDER, KEY, hash(request), "RESERVED", null, null, null, null, false)));
        when(identity.byPhone("0901000002")).thenReturn(recipient());
        when(identity.byId(SENDER)).thenReturn(sender("ACTIVE"));
        when(walletService.ensurePaymentWallet(SENDER)).thenReturn(senderWallet);
        when(transfers.countBySenderUserIdAndCreatedAtAfter(eq(SENDER), any())).thenReturn(0L);
        when(transfers.countDistinctRecipientsAfter(eq(SENDER), any())).thenReturn(0L);
        when(transfers.existsCompletedBetween(SENDER, RECIPIENT)).thenReturn(true);
        when(fraud.evaluate(any())).thenReturn(new FraudClient.FraudEvaluation(
                UUID.randomUUID(), "BLOCK", 100,
                List.of(new FraudClient.Reason("amount_above_block_limit", "too high", 100))));

        assertThatThrownBy(() -> service.initiate(SENDER, "Nam", "0901000001", "GOLD", KEY, request))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("fraud_blocked");
                    assertThat(ex.getReasons()).contains("amount_above_block_limit");
                });
        verify(executor, never()).execute(any());
        verify(idempotency).fail(eq(SENDER), eq(KEY), eq(403), eq("fraud_blocked"), anyString(), eq(false), any());
    }

    @Test
    void fails_closed_when_fraud_is_unavailable() {
        when(idempotency.reserve(eq(SENDER), eq(KEY), anyString()))
                .thenReturn(new IdempotencyStore.Reservation(true,
                        row(SENDER, KEY, hash(request), "RESERVED", null, null, null, null, false)));
        when(identity.byPhone("0901000002")).thenReturn(recipient());
        when(identity.byId(SENDER)).thenReturn(sender("ACTIVE"));
        when(walletService.ensurePaymentWallet(SENDER)).thenReturn(senderWallet);
        when(transfers.countBySenderUserIdAndCreatedAtAfter(eq(SENDER), any())).thenReturn(0L);
        when(transfers.countDistinctRecipientsAfter(eq(SENDER), any())).thenReturn(0L);
        when(transfers.existsCompletedBetween(SENDER, RECIPIENT)).thenReturn(true);
        when(fraud.evaluate(any())).thenThrow(ApiException.unavailable("fraud_unavailable", "down"));

        assertThatThrownBy(() -> service.initiate(SENDER, "Nam", "0901000001", "GOLD", KEY, request))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(ex.isRetryable()).isTrue();
                });
        verify(idempotency).fail(eq(SENDER), eq(KEY), eq(503), eq("fraud_unavailable"), anyString(), eq(true), any());
    }

    private IdentityClient.IdentityUser sender(String status) {
        return new IdentityClient.IdentityUser(SENDER, "0901000001", "Nguyễn Văn Nam", status,
                "GOLD", "VERIFIED", Instant.now());
    }

    private IdentityClient.IdentityUser recipient() {
        return new IdentityClient.IdentityUser(RECIPIENT, "0901000002", "Trần Hùng", "ACTIVE",
                "STANDARD", "VERIFIED", Instant.now());
    }

    private FraudClient.FraudEvaluation pass() {
        return new FraudClient.FraudEvaluation(UUID.randomUUID(), "PASS", 5, List.of());
    }

    private Transfer transfer() {
        Instant now = Instant.now();
        return new Transfer(
                UUID.randomUUID(), "TRF20261123000000TEST", KEY, hash(request),
                SENDER, "Nguyễn Văn Nam", "0901000001", senderWallet.getId(),
                RECIPIENT, "Trần Hùng", "0901000002", recipientWallet.getId(),
                request.amount(), "VND", request.note(), TransferStatus.COMPLETED,
                false, "PASS", UUID.randomUUID(), now, now);
    }

    private IdempotencyStore.Row row(UUID userId, String key, String hash, String state, UUID transferId,
                                     Integer responseStatus, String failureCode, String failureDetail,
                                     boolean retryable) {
        return new IdempotencyStore.Row(userId, key, hash, state, transferId, responseStatus,
                failureCode, failureDetail, retryable, UUID.randomUUID(), Instant.now());
    }

    private String hash(TransferRequest request) {
        String canonical = "0901000002" + "|"
                + request.amount().stripTrailingZeros().toPlainString() + "|VND|"
                + (request.note() == null ? "" : request.note().trim());
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
