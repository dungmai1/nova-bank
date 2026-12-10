package com.novabank.wallet.outbox;

import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Component;

import com.novabank.wallet.repository.OutboxEventRepository;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

/**
 * What an operator needs to see about the outbox: how much has not reached Kafka yet, how much gave
 * up (FAILED rows are parked, nothing retries them) and how stale the oldest waiting event is.
 * The gauges read the table when Prometheus scrapes, so no state is cached here.
 */
@Component
public class OutboxMetrics implements MeterBinder {

    public static final String PENDING = "outbox.pending";
    public static final String FAILED = "outbox.failed";
    public static final String OLDEST_PENDING_AGE = "outbox.oldest.pending.age.seconds";

    private final OutboxEventRepository outbox;

    public OutboxMetrics(OutboxEventRepository outbox) {
        this.outbox = outbox;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder(PENDING, outbox, repository -> repository.countByStatus("PENDING"))
                .description("Outbox events not yet published")
                .register(registry);
        Gauge.builder(FAILED, outbox, repository -> repository.countByStatus("FAILED"))
                .description("Outbox events that gave up after 10 attempts and need an operator")
                .register(registry);
        Gauge.builder(OLDEST_PENDING_AGE, outbox, repository -> ageSeconds(repository.oldestPendingCreatedAt()))
                .description("How long the oldest unpublished outbox event has been waiting")
                .register(registry);
    }

    private static double ageSeconds(Instant oldestPendingCreatedAt) {
        if (oldestPendingCreatedAt == null) {
            return 0d;
        }
        return Math.max(0d, Duration.between(oldestPendingCreatedAt, Instant.now()).toMillis() / 1000d);
    }
}
