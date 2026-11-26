package com.novabank.notification.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationView(
            UUID id,
            String kind,
            String title,
            String body,
            UUID transferId,
            String transactionId,
            String reference,
            BigDecimal amount,
            String currency,
            String direction,
            String counterpartyName,
            Instant readAt,
            Instant createdAt
    ) {
    }

    public record NotificationListResponse(List<NotificationView> items, long unreadCount, int count) {
    }
}
