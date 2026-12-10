package com.novabank.wallet.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "transfers")
public class Transfer {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String reference;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "sender_user_id", nullable = false)
    private UUID senderUserId;

    @Column(name = "sender_name", nullable = false, length = 255)
    private String senderName;

    @Column(name = "sender_phone", nullable = false, length = 20)
    private String senderPhone;

    @Column(name = "sender_wallet_id", nullable = false)
    private UUID senderWalletId;

    @Column(name = "recipient_user_id", nullable = false)
    private UUID recipientUserId;

    @Column(name = "recipient_name", nullable = false, length = 255)
    private String recipientName;

    @Column(name = "recipient_phone", nullable = false, length = 20)
    private String recipientPhone;

    @Column(name = "recipient_wallet_id", nullable = false)
    private UUID recipientWalletId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(length = 255)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransferStatus status;

    @Column(nullable = false)
    private boolean flagged;

    @Column(name = "fraud_decision", length = 20)
    private String fraudDecision;

    @Column(name = "fraud_evaluation_id")
    private UUID fraudEvaluationId;

    /** The score and the reasons behind {@link #fraudDecision}; null when there was no evaluation. */
    @Column(name = "fraud_score")
    private Integer fraudScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "fraud_reasons", columnDefinition = "jsonb")
    private String fraudReasons;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "completed_at", nullable = false)
    private Instant completedAt;

    protected Transfer() {
    }

    public Transfer(UUID id, String reference, String idempotencyKey, String requestHash,
                    UUID senderUserId, String senderName, String senderPhone, UUID senderWalletId,
                    UUID recipientUserId, String recipientName, String recipientPhone, UUID recipientWalletId,
                    BigDecimal amount, String currency, String note, TransferStatus status,
                    boolean flagged, String fraudDecision, UUID fraudEvaluationId,
                    Instant createdAt, Instant completedAt) {
        this.id = id;
        this.reference = reference;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.senderUserId = senderUserId;
        this.senderName = senderName;
        this.senderPhone = senderPhone;
        this.senderWalletId = senderWalletId;
        this.recipientUserId = recipientUserId;
        this.recipientName = recipientName;
        this.recipientPhone = recipientPhone;
        this.recipientWalletId = recipientWalletId;
        this.amount = amount;
        this.currency = currency;
        this.note = note;
        this.status = status;
        this.flagged = flagged;
        this.fraudDecision = fraudDecision;
        this.fraudEvaluationId = fraudEvaluationId;
        this.createdAt = createdAt;
        this.completedAt = completedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public UUID getSenderUserId() {
        return senderUserId;
    }

    public String getSenderName() {
        return senderName;
    }

    public String getSenderPhone() {
        return senderPhone;
    }

    public UUID getSenderWalletId() {
        return senderWalletId;
    }

    public UUID getRecipientUserId() {
        return recipientUserId;
    }

    public String getRecipientName() {
        return recipientName;
    }

    public String getRecipientPhone() {
        return recipientPhone;
    }

    public UUID getRecipientWalletId() {
        return recipientWalletId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getNote() {
        return note;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public boolean isFlagged() {
        return flagged;
    }

    public String getFraudDecision() {
        return fraudDecision;
    }

    public UUID getFraudEvaluationId() {
        return fraudEvaluationId;
    }

    /** Keeps the evidence beside the decision it explains; the JSON is already serialized. */
    public void recordFraudEvidence(Integer score, String reasonsJson) {
        this.fraudScore = score;
        this.fraudReasons = reasonsJson;
    }

    public Integer getFraudScore() {
        return fraudScore;
    }

    public String getFraudReasons() {
        return fraudReasons;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
