package com.novabank.wallet.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.novabank.wallet.client.FraudClient;
import com.novabank.wallet.client.FraudClient.EvaluationRequest;
import com.novabank.wallet.client.FraudClient.FraudEvaluation;
import com.novabank.wallet.client.IdentityClient;
import com.novabank.wallet.client.IdentityClient.IdentityUser;
import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.domain.Transfer;
import com.novabank.wallet.domain.Wallet;
import com.novabank.wallet.error.ApiException;
import com.novabank.wallet.error.FenceLostException;
import com.novabank.wallet.repository.LedgerEntryRepository;
import com.novabank.wallet.repository.TransferRepository;
import com.novabank.wallet.web.dto.TransferDtos.Counterparty;
import com.novabank.wallet.web.dto.TransferDtos.TransferRequest;
import com.novabank.wallet.web.dto.TransferDtos.TransferResponse;

/**
 * Orchestrates the transfer saga in the same order as the architecture sequence diagram:
 * reserve idempotency key → Identity (recipient, sender status) → Fraud (decision) → optional
 * high-value re-check → Wallet Core transaction (lock, ledger, outbox) → 201.
 *
 * <p>The sender's live status is re-read on every transfer: the token that carried the name, phone
 * and tier is up to 15 minutes old, so it cannot prove the sender is still allowed to send.
 */
@Service
public class TransferService {

    /** V4's unique index: at most one transfer per (sender, idempotency key). */
    private static final String SENDER_KEY_INDEX = "ux_transfers_sender_idempotency";

    private final WalletService walletService;
    private final TransferExecutor executor;
    private final IdempotencyStore idempotency;
    private final IdentityClient identity;
    private final FraudClient fraud;
    private final TransferRepository transfers;
    private final LedgerEntryRepository ledgerEntries;
    private final WalletProperties properties;

    public TransferService(WalletService walletService, TransferExecutor executor, IdempotencyStore idempotency,
                           IdentityClient identity, FraudClient fraud, TransferRepository transfers,
                           LedgerEntryRepository ledgerEntries, WalletProperties properties) {
        this.walletService = walletService;
        this.executor = executor;
        this.idempotency = idempotency;
        this.identity = identity;
        this.fraud = fraud;
        this.transfers = transfers;
        this.ledgerEntries = ledgerEntries;
        this.properties = properties;
    }

    public TransferOutcome initiate(UUID userId, String senderName, String senderPhone, String senderTier,
                                    String idempotencyKey, TransferRequest request) {
        String currency = request.currency() == null ? properties.currency() : request.currency().toUpperCase(Locale.ROOT);
        String recipientPhone = normalizePhone(request.recipientPhone());
        validate(request, currency);

        String requestHash = hashRequest(recipientPhone, request.amount(), currency, request.note());
        IdempotencyStore.Reservation reservation = idempotency.reserve(userId, idempotencyKey, requestHash);
        IdempotencyStore.Row row = reservation.row();
        UUID fenceToken = row.fenceToken();

        if (!reservation.inserted()) {
            if (!row.requestHash().equals(requestHash)) {
                throw ApiException.conflict("idempotency_key_reused",
                        "Idempotency-Key was already used with a different payload");
            }
            if ("COMPLETED".equals(row.state())) {
                return replayCompleted(userId, row);
            }
            if ("RESERVED".equals(row.state())) {
                // The holder may be dead (its reservation never finished) or merely slow. Only one
                // reclaimer can rotate the token; the holder's token stops matching from then on.
                Optional<UUID> reclaimed = idempotency.reclaim(userId, idempotencyKey);
                if (reclaimed.isEmpty()) {
                    // The original may have completed between our read and our reclaim attempt.
                    IdempotencyStore.Row current = idempotency.find(userId, idempotencyKey).orElse(row);
                    if ("COMPLETED".equals(current.state())) {
                        return replayCompleted(userId, current);
                    }
                    throw ApiException.conflict("request_in_progress",
                            "A request with this Idempotency-Key is still being processed");
                }
                fenceToken = reclaimed.get();
            }
            if ("FAILED".equals(row.state())) {
                // reopen() holds the cool-down itself, on the database clock: empty means the
                // failure is still too young to retry, and the caller gets it back.
                Optional<UUID> reopened = row.retryable()
                        ? idempotency.reopen(userId, idempotencyKey)
                        : Optional.empty();
                if (reopened.isEmpty()) {
                    throw replayFailure(row);
                }
                fenceToken = reopened.get();
            }
        }

        try {
            IdentityUser recipient = identity.byPhone(recipientPhone);
            if (!"ACTIVE".equalsIgnoreCase(recipient.status())) {
                throw ApiException.unprocessable("recipient_inactive", "Recipient account is not active");
            }
            if (recipient.userId().equals(userId)) {
                throw ApiException.unprocessable("self_transfer", "Cannot transfer to your own account");
            }

            // Before the fraud call and before any wallet work: a sender identity rejects (or no
            // longer knows) cannot send, and its 404 is about the sender, not the recipient.
            requireActiveSender(userId);

            Wallet senderWallet = walletService.ensurePaymentWallet(userId);
            Instant now = Instant.now();
            long accountAgeDays = Math.max(0,
                    ChronoUnit.DAYS.between(senderWallet.getCreatedAt(), now));
            int recentTransfers = (int) transfers.countBySenderUserIdAndCreatedAtAfter(
                    userId, now.minus(10, ChronoUnit.MINUTES));
            int distinctRecipients = (int) transfers.countDistinctRecipientsAfter(
                    userId, now.minus(24, ChronoUnit.HOURS));
            boolean newRecipient = !transfers.existsCompletedBetween(userId, recipient.userId());
            boolean highValue = request.amount().compareTo(properties.highValueThreshold()) >= 0;

            if (highValue) {
                // Optional branch in the diagram: re-read live status right before moving money.
                IdentityUser fresh = identity.byId(recipient.userId());
                if (!"ACTIVE".equalsIgnoreCase(fresh.status())) {
                    throw ApiException.unprocessable("recipient_inactive", "Recipient account is no longer active");
                }
            }

            FraudEvaluation evaluation = evaluateFraud(userId, senderPhone, senderTier, recipient, request,
                    currency, recentTransfers, distinctRecipients, accountAgeDays, newRecipient);
            boolean flagged;
            String decision;
            if (evaluation == null) {
                // Only reachable when nova.wallet.fraud-fail-open=true
                decision = "UNAVAILABLE";
                flagged = true;
            } else {
                decision = evaluation.decision();
                if ("BLOCK".equals(decision)) {
                    throw ApiException.forbidden("fraud_blocked",
                            "Transfer was blocked by fraud controls", reasonCodes(evaluation));
                }
                if (!"PASS".equals(decision) && !"FLAG".equals(decision)) {
                    throw ApiException.unavailable("fraud_unavailable",
                            "Fraud service returned an unknown decision");
                }
                flagged = "FLAG".equals(decision);
            }

            Wallet recipientWallet = walletService.ensurePaymentWallet(recipient.userId());

            TransferExecutor.Result result = executor.execute(new TransferExecutor.Command(
                    userId,
                    senderName,
                    senderPhone,
                    senderWallet.getId(),
                    recipient.userId(),
                    recipient.fullName(),
                    recipient.phone(),
                    recipientWallet.getId(),
                    request.amount(),
                    currency,
                    request.note(),
                    idempotencyKey,
                    fenceToken,
                    requestHash,
                    flagged,
                    decision,
                    evaluation == null ? null : evaluation.score(),
                    evaluation == null ? null : evaluation.reasons(),
                    evaluation == null ? null : evaluation.evaluationId()));

            return new TransferOutcome(
                    toResponse(result.transfer(), userId, String.valueOf(result.transactionId())), false);
        } catch (ApiException ex) {
            idempotency.fail(userId, idempotencyKey, ex.getStatus().value(), ex.getCode(),
                    ex.getMessage(), ex.isRetryable(), fenceToken);
            throw ex;
        } catch (RuntimeException ex) {
            if (fenceLost(ex)) {
                // A retry reclaimed this key while this request was in flight: the money
                // transaction has already rolled back whole, and the row now belongs to the
                // request that reclaimed it.
                throw ApiException.conflict("request_in_progress",
                        "This request lost its Idempotency-Key to a retry; nothing was moved");
            }
            idempotency.fail(userId, idempotencyKey, 500, "internal_error",
                    "Unexpected error while processing transfer", true, fenceToken);
            throw ex;
        }
    }

    /** The executor's transaction boundary wraps it, so look through the cause chain. */
    private static boolean fenceLost(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof FenceLostException) {
                return true;
            }
            // The transfers index on (sender_user_id, idempotency_key) refused the row: the same key
            // already produced a transfer, so a retry reclaimed this one's key and committed while
            // this request was still in flight. Its fence is stale even though it never reached
            // complete(); the transaction rolled back whole, and the outcome is the same 409.
            if (cause instanceof DataIntegrityViolationException
                    && String.valueOf(cause.getMessage()).contains(SENDER_KEY_INDEX)) {
                return true;
            }
        }
        return false;
    }

    private void requireActiveSender(UUID userId) {
        IdentityUser sender;
        try {
            sender = identity.byId(userId);
        } catch (ApiException ex) {
            // IdentityClient.byId gives a vanished user recipient semantics; for the sender the
            // same absence means the sender is not active, never "recipient_not_found".
            if ("recipient_not_found".equals(ex.getCode())) {
                throw senderInactive();
            }
            throw ex;
        }
        if (!"ACTIVE".equalsIgnoreCase(sender.status())) {
            throw senderInactive();
        }
    }

    private static ApiException senderInactive() {
        return ApiException.forbidden("sender_inactive", "Your account is not active for transfers", null);
    }

    private FraudEvaluation evaluateFraud(UUID userId, String senderPhone, String senderTier,
                                          IdentityUser recipient, TransferRequest request, String currency,
                                          int recentTransfers, int distinctRecipients, long accountAgeDays,
                                          boolean newRecipient) {
        try {
            return fraud.evaluate(new EvaluationRequest(
                    userId,
                    normalizePhone(senderPhone),
                    recipient.userId(),
                    recipient.phone(),
                    recipient.status(),
                    request.amount(),
                    currency,
                    senderTier,
                    recentTransfers,
                    distinctRecipients,
                    accountAgeDays,
                    newRecipient));
        } catch (ApiException ex) {
            if (ex.isRetryable() && properties.fraudFailOpen()) {
                return null;
            }
            throw ex;
        }
    }

    public TransferOutcome get(UUID userId, UUID transferId) {
        Transfer transfer = transfers.findVisibleToUser(transferId, userId)
                .orElseThrow(() -> ApiException.notFound("transfer_not_found", "Transfer not found"));
        UUID walletId = transfer.getSenderUserId().equals(userId)
                ? transfer.getSenderWalletId()
                : transfer.getRecipientWalletId();
        return new TransferOutcome(toResponse(transfer, userId, transactionId(transfer.getId(), walletId)), false);
    }

    private String transactionId(UUID transferId, UUID walletId) {
        return ledgerEntries.findByTransferIdAndWalletId(transferId, walletId)
                .map(entry -> String.valueOf(entry.getId()))
                .orElse(null);
    }

    public List<TransferResponse> recent(UUID userId, int limit) {
        int bounded = Math.max(1, Math.min(limit, 100));
        return transfers.findRecentForUser(userId, PageRequest.of(0, bounded)).stream()
                .map(transfer -> toResponse(transfer, userId, null))
                .toList();
    }

    private TransferOutcome replayCompleted(UUID userId, IdempotencyStore.Row row) {
        Transfer transfer = transfers.findById(row.transferId())
                .orElseThrow(() -> ApiException.internal("transfer_missing",
                        "Idempotent transfer record is missing"));
        return new TransferOutcome(
                toResponse(transfer, userId, transactionId(transfer.getId(), transfer.getSenderWalletId())), true);
    }

    private ApiException replayFailure(IdempotencyStore.Row row) {
        HttpStatus status = row.responseStatus() == null
                ? HttpStatus.BAD_REQUEST
                : HttpStatus.valueOf(row.responseStatus());
        return new ApiException(
                status,
                row.failureCode() == null ? "request_failed" : row.failureCode(),
                row.failureDetail() == null ? "The original request failed" : row.failureDetail(),
                row.retryable(),
                null);
    }

    public static TransferResponse toResponse(Transfer transfer, UUID viewerId, String transactionId) {
        boolean outgoing = transfer.getSenderUserId().equals(viewerId);
        Counterparty counterparty = outgoing
                ? new Counterparty(transfer.getRecipientUserId(), transfer.getRecipientName(),
                        transfer.getRecipientPhone())
                : new Counterparty(transfer.getSenderUserId(), transfer.getSenderName(),
                        transfer.getSenderPhone());
        return new TransferResponse(
                transfer.getId(),
                transfer.getReference(),
                outgoing ? "OUTGOING" : "INCOMING",
                counterparty,
                transfer.getAmount(),
                transfer.getCurrency(),
                transfer.getStatus().name(),
                transfer.isFlagged(),
                transfer.getNote(),
                transfer.getCreatedAt(),
                transfer.getCompletedAt(),
                transactionId);
    }

    private void validate(TransferRequest request, String currency) {
        BigDecimal amount = request.amount();
        if (amount == null || amount.signum() <= 0) {
            throw ApiException.badRequest("invalid_amount", "Amount must be greater than zero");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw ApiException.badRequest("invalid_amount_scale", "Amount supports at most 2 decimals");
        }
        if (amount.compareTo(properties.maxTransferAmount()) > 0) {
            throw ApiException.badRequest("amount_above_limit",
                    "Amount exceeds the per-transfer limit of " + properties.maxTransferAmount());
        }
        if (!currency.equals(properties.currency())) {
            throw ApiException.badRequest("unsupported_currency",
                    "Only " + properties.currency() + " is supported");
        }
    }

    private static String hashRequest(String phone, BigDecimal amount, String currency, String note) {
        String canonical = phone + "|" + amount.stripTrailingZeros().toPlainString() + "|"
                + currency + "|" + (note == null ? "" : note.trim());
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String normalizePhone(String phone) {
        String normalized = phone == null ? "" : phone.replaceAll("[\\s.-]", "");
        if (normalized.startsWith("+84")) {
            return "0" + normalized.substring(3);
        }
        return normalized;
    }

    private static List<String> reasonCodes(FraudEvaluation evaluation) {
        return evaluation.reasons() == null ? List.of()
                : evaluation.reasons().stream().map(FraudClient.Reason::code).toList();
    }

    public record TransferOutcome(TransferResponse response, boolean replay) {
    }
}
