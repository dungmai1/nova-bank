package com.novabank.wallet.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRelay relay;

    public OutboxPublisher(OutboxRelay relay) {
        this.relay = relay;
    }

    @Scheduled(fixedDelayString = "${nova.wallet.outbox.poll-interval-ms:500}")
    public void tick() {
        try {
            int published = relay.publishPending();
            if (published > 0) {
                log.debug("Published {} outbox events", published);
            }
        } catch (Exception e) {
            log.warn("Outbox poll failed: {}", e.getMessage());
        }
    }
}
