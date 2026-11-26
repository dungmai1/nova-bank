package com.novabank.notification.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A persisted, server-side notification. Read state belongs to the user, not the browser. */
@Entity
@Table(name = "notifications")
public class Notification {

    public static final String KIND_TRANSACTION = "TRANSACTION";
    public static final String KIND_SECURITY = "SECURITY";

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 20)
    private String kind;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false, length = 500)
    private String body;

    @Column(name = "transfer_id")
    private UUID transferId;

    @Column(name = "transaction_id", length = 40)
    private String transactionId;

    @Column(length = 32)
    private String reference;

    @Column(precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(length = 3)
    private String currency;

    @Column(length = 10)
    private String direction;

    @Column(name = "counterparty_name", length = 255)
    private String counterpartyName;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Notification() {
    }

    public Notification(UUID id, UUID userId, String kind, String title, String body,
                        UUID transferId, String transactionId, String reference,
                        BigDecimal amount, String currency, String direction,
                        String counterpartyName, Instant createdAt) {
        this.id = id;
        this.userId = userId;
        this.kind = kind;
        this.title = title;
        this.body = body;
        this.transferId = transferId;
        this.transactionId = transactionId;
        this.reference = reference;
        this.amount = amount;
        this.currency = currency;
        this.direction = direction;
        this.counterpartyName = counterpartyName;
        this.createdAt = createdAt;
    }

    public void markRead(Instant when) {
        if (readAt == null) {
            readAt = when;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getKind() {
        return kind;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public String getReference() {
        return reference;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDirection() {
        return direction;
    }

    public String getCounterpartyName() {
        return counterpartyName;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
