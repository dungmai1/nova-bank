package com.novabank.wallet.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * An operator has to be able to see the outbox backlog and the table has to stop growing: FAILED
 * rows are parked forever, so they must be visible; PUBLISHED rows are dead weight once delivered.
 *
 * <p>Runs against a real PostgreSQL container and drives the scheduled purge the way the
 * application does. Metric names are asserted as the operational contract a dashboard scrapes.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "nova.wallet.demo-seed=false",
                "nova.wallet.outbox.poll-interval-ms=3600000",
                "nova.wallet.outbox.purge-interval-ms=500",
                "nova.wallet.outbox.retention=7d"
        })
@Testcontainers(disabledWithoutDocker = true)
class OutboxOperabilityTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("wallet_db")
            .withUsername("novabank")
            .withPassword("novabank");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    /** The relay would publish the PENDING row; this test is about seeing and purging rows. */
    @MockitoBean
    OutboxPublisher outboxPublisher;

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    MeterRegistry meters;

    @BeforeEach
    void emptyOutbox() {
        jdbc.update("delete from outbox_events");
    }

    @Test
    void gauges_report_the_pending_backlog_the_failed_rows_and_the_age_of_the_oldest_pending() {
        Instant now = Instant.now();
        insert("FAILED", now.minus(Duration.ofDays(9)), null);
        insert("PENDING", now.minus(Duration.ofMinutes(30)), null);
        insert("PUBLISHED", now.minus(Duration.ofDays(10)), now.minus(Duration.ofDays(10)));

        assertThat(gauge("outbox.pending")).isEqualTo(1.0);
        assertThat(gauge("outbox.failed")).isEqualTo(1.0);
        assertThat(gauge("outbox.oldest.pending.age.seconds")).isBetween(25 * 60.0, 35 * 60.0);
    }

    @Test
    void the_scheduled_purge_deletes_only_published_rows_past_retention() throws Exception {
        Instant now = Instant.now();
        UUID failed = insert("FAILED", now.minus(Duration.ofDays(9)), null);
        UUID pending = insert("PENDING", now.minus(Duration.ofMinutes(30)), null);
        UUID oldPublished = insert("PUBLISHED", now.minus(Duration.ofDays(10)), now.minus(Duration.ofDays(10)));
        UUID recentPublished = insert("PUBLISHED", now.minus(Duration.ofMinutes(5)), now.minus(Duration.ofMinutes(5)));

        awaitDeleted(oldPublished);

        assertThat(ids())
                .as("only the delivered row past the 7 day retention is gone")
                .containsExactlyInAnyOrder(failed, pending, recentPublished);
    }

    private double gauge(String name) {
        Gauge gauge = meters.find(name).gauge();
        assertThat(gauge).as("%s must be registered for an operator to read it", name).isNotNull();
        return gauge.value();
    }

    private void awaitDeleted(UUID id) throws InterruptedException {
        Instant deadline = Instant.now().plusSeconds(15);
        while (Instant.now().isBefore(deadline)) {
            if (!ids().contains(id)) {
                return;
            }
            Thread.sleep(200);
        }
        assertThat(ids()).as("the scheduled purge must delete %s", id).doesNotContain(id);
    }

    private List<UUID> ids() {
        return jdbc.queryForList("select id from outbox_events", UUID.class);
    }

    private UUID insert(String status, Instant createdAt, Instant publishedAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into outbox_events
                    (id, aggregate_type, aggregate_id, event_type, payload, status, attempts, created_at, published_at)
                values (?, 'transfer', ?, 'wallet.transfer-completed.v1', '{}'::jsonb, ?, 0, ?, ?)
                """, id, UUID.randomUUID(), status, Timestamp.from(createdAt),
                publishedAt == null ? null : Timestamp.from(publishedAt));
        return id;
    }
}
