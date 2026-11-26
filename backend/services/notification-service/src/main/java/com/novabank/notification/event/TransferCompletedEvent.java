package com.novabank.notification.event;

/**
 * Wire contract published by wallet-core's outbox (`wallet.transfer-completed.v1`).
 * Unknown fields are ignored so the producer can add fields without redeploying consumers.
 */
public record TransferCompletedEvent(
        Integer schemaVersion,
        String eventId,
        String eventType,
        String occurredAt,
        String transferId,
        String reference,
        String senderUserId,
        String senderName,
        String recipientUserId,
        String recipientName,
        String senderTransactionId,
        String recipientTransactionId,
        String amount,
        String currency,
        String note,
        String status,
        Boolean flagged,
        String fraudDecision,
        String fraudEvaluationId
) {
}
