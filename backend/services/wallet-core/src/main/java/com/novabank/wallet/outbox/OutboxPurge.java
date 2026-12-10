package com.novabank.wallet.outbox;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.wallet.repository.OutboxEventRepository;

/**
 * Keeps outbox_events from growing forever. Only rows already published to Kafka and older than the
 * retention window are deleted; PENDING and FAILED rows are never touched, so a purge can never
 * drop an event the system still has to deliver or an operator still has to look at.
 */
@Component
public class OutboxPurge {

    private static final Logger log = LoggerFactory.getLogger(OutboxPurge.class);

    private final OutboxEventRepository outbox;
    private final Duration retention;

    public OutboxPurge(OutboxEventRepository outbox,
                       @Value("${nova.wallet.outbox.retention:7d}") Duration retention) {
        this.outbox = outbox;
        this.retention = retention;
    }

    @Scheduled(fixedDelayString = "${nova.wallet.outbox.purge-interval-ms:3600000}")
    @Transactional
    public void purge() {
        try {
            int deleted = outbox.deletePublishedBefore(Instant.now().minus(retention));
            if (deleted > 0) {
                log.info("Purged {} published outbox events older than {}", deleted, retention);
            }
        } catch (Exception e) {
            log.warn("Outbox purge failed: {}", e.getMessage());
        }
    }
}
