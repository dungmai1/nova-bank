package com.novabank.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import com.novabank.notification.config.NotificationProperties;
import com.novabank.notification.domain.Notification;
import com.novabank.notification.repository.NotificationRepository;

import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class TransferCompletedListenerTest {

    private static final UUID SENDER = UUID.fromString("11111111-1111-4111-8111-000000000001");
    private static final UUID RECIPIENT = UUID.fromString("11111111-1111-4111-8111-000000000002");
    private static final UUID EVENT = UUID.fromString("22222222-2222-4222-8222-000000000001");
    private static final UUID TRANSFER = UUID.fromString("33333333-3333-4333-8333-000000000001");

    @Mock
    JdbcTemplate jdbc;
    @Mock
    NotificationRepository notifications;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final NotificationProperties properties = new NotificationProperties(
            "dev-gateway-token", "wallet.transfer-completed.v1", "notification-service");

    @Test
    void stores_one_notification_per_party() {
        when(jdbc.update(anyString(), any(), any(), any())).thenReturn(1);
        TransferCompletedListener listener = new TransferCompletedListener(
                jdbc, notifications, jsonMapper, properties);

        listener.onTransferCompleted(record(json()));

        ArgumentCaptor<List<Notification>> captor = listCaptor();
        verify(notifications).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
        assertThat(captor.getValue())
                .extracting(Notification::getUserId, Notification::getDirection, Notification::getAmount)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(SENDER, "OUTGOING", new java.math.BigDecimal("25.00")),
                        org.assertj.core.groups.Tuple.tuple(RECIPIENT, "INCOMING", new java.math.BigDecimal("25.00")));
        assertThat(captor.getValue()).allSatisfy(notification -> {
            assertThat(notification.getTitle()).isNotBlank();
            assertThat(notification.getBody()).contains(notification.getCounterpartyName());
            assertThat(notification.getTransactionId()).isNotBlank();
        });
    }

    @Test
    void ignores_a_duplicate_event_before_writing_notifications() {
        when(jdbc.update(anyString(), any(), any(), any())).thenReturn(0);
        TransferCompletedListener listener = new TransferCompletedListener(
                jdbc, notifications, jsonMapper, properties);

        listener.onTransferCompleted(record(json()));

        verify(notifications, never()).saveAll(any());
    }

    @Test
    void rejects_a_malformed_payload_so_the_error_handler_can_dead_letter_it() {
        TransferCompletedListener listener = new TransferCompletedListener(
                jdbc, notifications, jsonMapper, properties);

        assertThatThrownBy(() -> listener.onTransferCompleted(
                new ConsumerRecord<>("wallet.transfer-completed.v1", 0, 1, "bad", "{\"eventId\":\"not-a-uuid\"}")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("eventId");
        verify(jdbc, never()).update(anyString(), any(), any(), any());
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<List<Notification>> listCaptor() {
        return ArgumentCaptor.forClass((Class<List<Notification>>) (Class<?>) List.class);
    }

    private static ConsumerRecord<String, String> record(String payload) {
        return new ConsumerRecord<>("wallet.transfer-completed.v1", 0, 0, EVENT.toString(), payload);
    }

    private String json() {
        return """
                {
                  "schemaVersion": 1,
                  "eventId": "%s",
                  "eventType": "wallet.transfer-completed.v1",
                  "occurredAt": "2026-11-26T07:00:00Z",
                  "transferId": "%s",
                  "reference": "TRF20261126070000ABC123",
                  "senderUserId": "%s",
                  "senderName": "Nguyễn Văn Nam",
                  "recipientUserId": "%s",
                  "recipientName": "Recipient",
                  "senderTransactionId": "101",
                  "recipientTransactionId": "102",
                  "amount": "25.00",
                  "currency": "VND",
                  "note": "Lunch",
                  "status": "COMPLETED",
                  "flagged": false
                }
                """.formatted(EVENT, TRANSFER, SENDER, RECIPIENT);
    }
}
