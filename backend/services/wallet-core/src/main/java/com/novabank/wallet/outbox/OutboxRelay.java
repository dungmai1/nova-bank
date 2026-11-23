package com.novabank.wallet.outbox;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.domain.OutboxEvent;
import com.novabank.wallet.repository.OutboxEventRepository;

@Service
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository outbox;
    private final KafkaTemplate<Object, Object> kafka;
    private final WalletProperties properties;

    public OutboxRelay(OutboxEventRepository outbox, KafkaTemplate<Object, Object> kafka,
                       WalletProperties properties) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.properties = properties;
    }

    @Transactional
    public int publishPending() {
        List<OutboxEvent> events = outbox.findPending(PageRequest.of(0, 20));
        int published = 0;
        for (OutboxEvent event : events) {
            try {
                kafka.send(properties.kafkaTopic(), event.getId().toString(), event.getPayload())
                        .get(5, TimeUnit.SECONDS);
                event.markPublished(Instant.now());
                published++;
            } catch (Exception e) {
                event.markFailedAttempt();
                log.warn("Outbox publish failed (attempt {}): {}", event.getAttempts(), e.getMessage());
            }
        }
        return published;
    }
}
