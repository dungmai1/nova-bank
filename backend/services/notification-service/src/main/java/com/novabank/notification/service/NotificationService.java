package com.novabank.notification.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.notification.domain.Notification;
import com.novabank.notification.repository.NotificationRepository;
import com.novabank.notification.web.dto.NotificationDtos.NotificationListResponse;
import com.novabank.notification.web.dto.NotificationDtos.NotificationView;

@Service
public class NotificationService {

    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public NotificationListResponse list(UUID userId, int limit) {
        int bounded = Math.max(1, Math.min(limit, 100));
        List<NotificationView> items = notifications
                .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, bounded))
                .stream()
                .map(NotificationService::toView)
                .toList();
        return new NotificationListResponse(items, notifications.countByUserIdAndReadAtIsNull(userId), items.size());
    }

    /** Unknown or foreign ids are a no-op: read state is idempotent and leaks nothing. */
    @Transactional
    public void markRead(UUID userId, UUID notificationId) {
        notifications.findById(notificationId)
                .filter(notification -> notification.getUserId().equals(userId))
                .ifPresent(notification -> notification.markRead(Instant.now()));
    }

    @Transactional
    public void markAllRead(UUID userId) {
        notifications.markAllRead(userId, Instant.now());
    }

    private static NotificationView toView(Notification notification) {
        return new NotificationView(
                notification.getId(),
                notification.getKind(),
                notification.getTitle(),
                notification.getBody(),
                notification.getTransferId(),
                notification.getTransactionId(),
                notification.getReference(),
                notification.getAmount(),
                notification.getCurrency(),
                notification.getDirection(),
                notification.getCounterpartyName(),
                notification.getReadAt(),
                notification.getCreatedAt());
    }
}
