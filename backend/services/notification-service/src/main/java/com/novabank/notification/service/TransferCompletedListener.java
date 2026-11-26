package com.novabank.notification.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.notification.config.NotificationProperties;
import com.novabank.notification.domain.Notification;
import com.novabank.notification.event.TransferCompletedEvent;
import com.novabank.notification.repository.NotificationRepository;

import tools.jackson.databind.json.JsonMapper;

/**
 * At-least-once consumer. The processed-events insert and the notification rows commit in the
 * same transaction, so a crash or a duplicate delivery cannot create a second notification.
 */
@Service
public class TransferCompletedListener {

    private static final Logger log = LoggerFactory.getLogger(TransferCompletedListener.class);

    private static final String DEDUPE_SQL = """
            insert into processed_events (event_id, consumer_group, processed_at)
            values (?, ?, ?)
            on conflict (event_id, consumer_group) do nothing
            """;

    private final JdbcTemplate jdbc;
    private final NotificationRepository notifications;
    private final JsonMapper jsonMapper;
    private final NotificationProperties properties;

    public TransferCompletedListener(JdbcTemplate jdbc, NotificationRepository notifications,
                                     JsonMapper jsonMapper, NotificationProperties properties) {
        this.jdbc = jdbc;
        this.notifications = notifications;
        this.jsonMapper = jsonMapper;
        this.properties = properties;
    }

    @KafkaListener(
            topics = "${nova.notification.kafka-topic}",
            groupId = "${spring.kafka.consumer.group-id}")
    @Transactional
    public void onTransferCompleted(ConsumerRecord<String, String> record) {
        TransferCompletedEvent event = parse(record.value());
        UUID eventId = uuid(event.eventId(), "eventId");
        UUID transferId = uuid(event.transferId(), "transferId");
        UUID senderUserId = uuid(event.senderUserId(), "senderUserId");
        UUID recipientUserId = uuid(event.recipientUserId(), "recipientUserId");
        BigDecimal amount = amount(event.amount());
        Instant occurredAt = occurredAt(event.occurredAt());
        boolean flagged = Boolean.TRUE.equals(event.flagged());

        int inserted = jdbc.update(DEDUPE_SQL, eventId, properties.consumerGroup(), OffsetDateTime.now(ZoneOffset.UTC));
        if (inserted == 0) {
            log.info("Duplicate transfer event ignored: eventId={}, partition={}, offset={}",
                    eventId, record.partition(), record.offset());
            return;
        }

        String senderName = fallback(event.senderName(), "Nova Bank");
        String recipientName = fallback(event.recipientName(), "Nova Bank");
        String senderBody = "Đã chuyển khoản đến " + recipientName;
        String recipientBody = "Nhận khoản tiền từ " + senderName;
        if (event.note() != null && !event.note().isBlank()) {
            senderBody += " · " + event.note().trim();
            recipientBody += " · " + event.note().trim();
        }
        if (flagged) {
            senderBody += " · Giao dịch đang được kiểm tra";
            recipientBody += " · Giao dịch đang được kiểm tra";
        }

        notifications.saveAll(List.of(
                new Notification(
                        UUID.randomUUID(), senderUserId, Notification.KIND_TRANSACTION,
                        "Chuyển tiền thành công", senderBody,
                        transferId, event.senderTransactionId(), event.reference(),
                        amount, event.currency(), "OUTGOING", recipientName, occurredAt),
                new Notification(
                        UUID.randomUUID(), recipientUserId, Notification.KIND_TRANSACTION,
                        "Nhận tiền", recipientBody,
                        transferId, event.recipientTransactionId(), event.reference(),
                        amount, event.currency(), "INCOMING", senderName, occurredAt)));

        log.info("Transfer notifications stored: eventId={}, transferId={}, sender={}, recipient={}",
                eventId, transferId, senderUserId, recipientUserId);
    }

    private TransferCompletedEvent parse(String payload) {
        try {
            return jsonMapper.readValue(payload, TransferCompletedEvent.class);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Malformed transfer-completed payload", e);
        }
    }

    private static UUID uuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Transfer event has an invalid " + field + ": " + value, e);
        }
    }

    private static BigDecimal amount(String value) {
        try {
            BigDecimal amount = new BigDecimal(value);
            if (amount.signum() <= 0) {
                throw new NumberFormatException("amount must be positive");
            }
            return amount;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Transfer event has an invalid amount: " + value, e);
        }
    }

    private static Instant occurredAt(String value) {
        try {
            return Instant.parse(value);
        } catch (RuntimeException e) {
            return Instant.now();
        }
    }

    private static String fallback(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
