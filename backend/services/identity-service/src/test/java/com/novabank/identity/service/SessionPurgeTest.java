package com.novabank.identity.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.novabank.identity.web.dto.AuthDtos.AuthResponse;
import com.novabank.identity.web.dto.AuthDtos.RegisterRequest;

/**
 * The purge is a job of its own: when its delete fails the failure is logged and its transaction is
 * rolled back on its own. A purge that fails inside the caller's transaction leaves that
 * transaction aborted, so the caller loses the write it was making for reasons that have nothing to
 * do with the purge. Here PostgreSQL itself refuses the delete (a trigger raises), which aborts the
 * transaction the delete ran in.
 *
 * <p>Docker must be reachable; without it the class is skipped, like the other identity DB tests.
 */
@SpringBootTest(
        properties = {
                "nova.identity.demo-seed=false",
                // the scheduled run must not interfere; the test calls the purge itself
                "nova.identity.session-purge-interval-ms=3600000"
        })
@Testcontainers(disabledWithoutDocker = true)
class SessionPurgeTest {

    private static final String PASSWORD = "Nova@123456";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("identity_db")
            .withUsername("novabank")
            .withPassword("novabank");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    AuthService authService;
    @Autowired
    SessionPurge sessionPurge;
    @Autowired
    PlatformTransactionManager transactionManager;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void a_failed_purge_rolls_back_on_its_own_and_does_not_abort_its_caller() {
        AuthResponse registration = authService.register(
                new RegisterRequest("0903000001", "purge1@novabank.vn", "Nam", PASSWORD));
        UUID userId = registration.user().id();
        UUID expired = expiredSession(userId);
        UUID probe = UUID.randomUUID();
        refuseDeletes();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            sessionPurge.purge();   // the delete fails and is contained
            jdbc.update("insert into auth_sessions (id, user_id, refresh_token_hash, expires_at, created_at) "
                    + "values (?, ?, ?, now() + interval '1 day', now())", probe, userId, "probe-" + probe);
        });

        assertThat(jdbc.queryForObject("select count(*) from auth_sessions where id = ?",
                Integer.class, probe)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from auth_sessions where id = ?",
                Integer.class, expired)).isEqualTo(1);
    }

    private UUID expiredSession(UUID userId) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into auth_sessions (id, user_id, refresh_token_hash, expires_at, created_at) "
                + "values (?, ?, ?, now() - interval '1 day', now() - interval '2 days')",
                id, userId, "expired-" + id);
        return id;
    }

    /** PostgreSQL refuses the purge's delete, the way a real database failure would. */
    private void refuseDeletes() {
        jdbc.execute("create function refuse_delete() returns trigger as $$ "
                + "begin raise exception 'deletes are refused'; end; $$ language plpgsql");
        jdbc.execute("create trigger auth_sessions_no_delete before delete on auth_sessions "
                + "for each row execute function refuse_delete()");
    }
}
