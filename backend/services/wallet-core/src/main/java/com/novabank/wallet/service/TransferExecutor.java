package com.novabank.wallet.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.wallet.client.FraudClient;
import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.domain.Direction;
import com.novabank.wallet.domain.LedgerEntry;
import com.novabank.wallet.domain.OutboxEvent;
import com.novabank.wallet.domain.Transfer;
import com.novabank.wallet.domain.TransferStatus;
import com.novabank.wallet.domain.Wallet;
import com.novabank.wallet.error.ApiException;
import com.novabank.wallet.repository.LedgerEntryRepository;
import com.novabank.wallet.repository.OutboxEventRepository;
import com.novabank.wallet.repository.TransferRepository;
import com.novabank.wallet.repository.WalletRepository;

import tools.jackson.databind.json.JsonMapper;

/**
 * The money-moving transaction:
 * lock wallets in a deterministic order → validate → debit/credit → two ledger lines →
 * transfer row → outbox event → mark the idempotency key completed. All or nothing.
 */
@Service
public class TransferExecutor {

    private static final DateTimeFormatter REF_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);

    private final WalletRepository wallets;
    private final TransferRepository transfers;
    private final LedgerEntryRepository ledgerEntries;
    private final OutboxEventRepository outbox;
    private final IdempotencyStore idempotency;
    private final JsonMapper jsonMapper;
    private final WalletProperties properties;

    public TransferExecutor(WalletRepository wallets, TransferRepository transfers,
                            LedgerEntryRepository ledgerEntries, OutboxEventRepository outbox,
                            IdempotencyStore idempotency, JsonMapper jsonMapper, WalletProperties properties) {
        this.wallets = wallets;
        this.transfers = transfers;
        this.ledgerEntries = ledgerEntries;
        this.outbox = outbox;
        this.idempotency = idempotency;
        this.jsonMapper = jsonMapper;
        this.properties = properties;
    }

    @Transactional
    public Result execute(Command command) {
        List<UUID> ids = List.of(command.senderWalletId(), command.recipientWalletId())
                .stream().sorted().toList();
        Map<UUID, Wallet> locked = new LinkedHashMap<>();
        for (Wallet wallet : wallets.lockAllByIdIn(ids)) {
            locked.put(wallet.getId(), wallet);
        }
        Wallet sender = locked.get(command.senderWalletId());
        Wallet recipient = locked.get(command.recipientWalletId());
        if (sender == null || recipient == null) {
            throw ApiException.internal("wallet_missing", "Wallet disappeared during transfer");
        }
        if (!sender.isActive() || !recipient.isActive()) {
            throw ApiException.unprocessable("wallet_not_active", "Wallet is not active");
        }
        if (sender.getBalance().compareTo(command.amount()) < 0) {
            throw ApiException.unprocessable("insufficient_funds", "Insufficient balance");
        }

        sender.debit(command.amount());
        recipient.credit(command.amount());
        wallets.save(sender);
        wallets.save(recipient);

        Instant now = Instant.now();
        UUID transferId = UUID.randomUUID();
        String reference = "TRF" + REF_FORMAT.format(now) + randomSuffix();
        Transfer transfer = new Transfer(
                transferId,
                reference,
                command.idempotencyKey(),
                command.requestHash(),
                command.senderUserId(),
                command.senderName(),
                command.senderPhone(),
                sender.getId(),
                command.recipientUserId(),
                command.recipientName(),
                command.recipientPhone(),
                recipient.getId(),
                command.amount(),
                command.currency(),
                command.note(),
                TransferStatus.COMPLETED,
                command.flagged(),
                command.fraudDecision(),
                command.fraudEvaluationId(),
                now,
                now);
        transfer.recordFraudEvidence(command.fraudScore(), reasonsJson(command.fraudReasons()));
        transfers.save(transfer);

        List<LedgerEntry> entries = ledgerEntries.saveAll(List.of(
                new LedgerEntry(transferId, sender.getId(), Direction.DEBIT, command.amount(),
                        sender.getBalance(), "Chuyển tiền đến " + command.recipientName(), now),
                new LedgerEntry(transferId, recipient.getId(), Direction.CREDIT, command.amount(),
                        recipient.getBalance(), "Nhận tiền từ " + command.senderName(), now)));

        UUID eventId = UUID.randomUUID();
        outbox.save(new OutboxEvent(
                eventId,
                "WalletTransfer",
                transferId,
                properties.kafkaTopic(),
                payload(eventId, transfer, entries.get(0).getId(), entries.get(1).getId()),
                now));

        idempotency.complete(command.senderUserId(), command.idempotencyKey(), transferId, 201,
                command.idempotencyFence());
        return new Result(transfer, entries.get(0).getId());
    }

    private String reasonsJson(List<FraudClient.Reason> reasons) {
        if (reasons == null) {
            return null;
        }
        try {
            return jsonMapper.writeValueAsString(reasons);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Cannot serialize fraud reasons", e);
        }
    }

    private String payload(UUID eventId, Transfer transfer, long senderTransactionId,
                           long recipientTransactionId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("schemaVersion", 1);
        payload.put("eventId", eventId.toString());
        payload.put("eventType", properties.kafkaTopic());
        payload.put("occurredAt", transfer.getCompletedAt().toString());
        payload.put("transferId", transfer.getId().toString());
        payload.put("reference", transfer.getReference());
        payload.put("senderUserId", transfer.getSenderUserId().toString());
        payload.put("senderName", transfer.getSenderName());
        payload.put("recipientUserId", transfer.getRecipientUserId().toString());
        payload.put("recipientName", transfer.getRecipientName());
        payload.put("senderTransactionId", String.valueOf(senderTransactionId));
        payload.put("recipientTransactionId", String.valueOf(recipientTransactionId));
        payload.put("amount", transfer.getAmount().toPlainString());
        payload.put("currency", transfer.getCurrency());
        payload.put("note", transfer.getNote());
        payload.put("status", transfer.getStatus().name());
        payload.put("flagged", transfer.isFlagged());
        payload.put("fraudDecision", transfer.getFraudDecision());
        payload.put("fraudEvaluationId",
                transfer.getFraudEvaluationId() == null ? null : transfer.getFraudEvaluationId().toString());
        try {
            return jsonMapper.writeValueAsString(payload);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Cannot serialize outbox payload", e);
        }
    }

    private static String randomSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }

    /** The transfer plus the sender's ledger entry id, used to deep-link the receipt. */
    public record Result(Transfer transfer, long transactionId) {
    }

    public record Command(
            UUID senderUserId,
            String senderName,
            String senderPhone,
            UUID senderWalletId,
            UUID recipientUserId,
            String recipientName,
            String recipientPhone,
            UUID recipientWalletId,
            BigDecimal amount,
            String currency,
            String note,
            String idempotencyKey,
            UUID idempotencyFence,
            String requestHash,
            boolean flagged,
            String fraudDecision,
            Integer fraudScore,
            List<FraudClient.Reason> fraudReasons,
            UUID fraudEvaluationId
    ) {
    }
}
