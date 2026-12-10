package com.novabank.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.novabank.identity.error.ApiException;
import com.novabank.identity.security.JwtService;
import com.novabank.identity.web.dto.AuthDtos.AuthResponse;
import com.novabank.identity.web.dto.AuthDtos.LoginRequest;
import com.novabank.identity.web.dto.AuthDtos.RegisterRequest;

/**
 * A user holds at most nova.identity.sessions.max-per-user active refresh sessions (3 here). The
 * oldest is revoked with reason SESSION_CAP in the transaction that inserts the new one, so the cap
 * holds under concurrency; a token revoked that way is a plain 401, never reuse, so the 11th device
 * logging in cannot log every other device out.
 *
 * <p>Docker must be reachable; without it the class is skipped, like the other identity DB tests.
 */
@SpringBootTest(
        properties = {
                "nova.identity.demo-seed=false",
                "nova.identity.sessions.max-per-user=3"
        })
@Testcontainers(disabledWithoutDocker = true)
class SessionCapTest {

    private static final String PASSWORD = "Nova@123456";
    private static final int CAP = 3;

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
    JwtService jwtService;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void a_login_at_the_cap_revokes_the_oldest_session_with_reason_session_cap() {
        List<AuthResponse> sessions = userWithSessions("1", CAP);
        UUID userId = sessions.getFirst().user().id();
        assertThat(activeSessions(userId)).isEqualTo(CAP);

        AuthResponse newest = login("1");

        assertThat(activeSessions(userId)).isEqualTo(CAP);
        assertThat(revokedReason(sessions.get(0).refreshToken())).isEqualTo("SESSION_CAP");
        assertThat(revokedReason(sessions.get(1).refreshToken())).isNull();
        assertThat(revokedReason(sessions.get(2).refreshToken())).isNull();
        assertThat(revokedReason(newest.refreshToken())).isNull();
    }

    /** Reuse detection must not treat the cap as an attack: the other devices stay logged in. */
    @Test
    void replaying_a_cap_revoked_token_is_a_plain_401_and_does_not_revoke_the_others() {
        List<AuthResponse> sessions = userWithSessions("2", CAP);
        UUID userId = sessions.getFirst().user().id();
        login("2");

        assertThatThrownBy(() -> authService.refresh(sessions.getFirst().refreshToken()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(401);
                    assertThat(ex.getCode()).isEqualTo("invalid_refresh_token");
                });

        assertThat(activeSessions(userId)).isEqualTo(CAP);
        assertThat(jdbc.queryForObject("select count(*) from auth_sessions "
                + "where user_id = ? and revoked_reason = 'REUSE'", Integer.class, userId)).isZero();
    }

    /** The grace-window sibling is an extra session like any other: it too is bounded by the cap. */
    @Test
    void a_sibling_issued_inside_the_grace_window_is_bounded_by_the_cap() {
        List<AuthResponse> sessions = userWithSessions("3", CAP);
        UUID userId = sessions.getFirst().user().id();
        String newest = sessions.getLast().refreshToken();

        authService.refresh(newest);          // rotation: still CAP active sessions
        assertThat(activeSessions(userId)).isEqualTo(CAP);
        authService.refresh(newest);          // replay inside the grace window: a sibling

        assertThat(activeSessions(userId)).isEqualTo(CAP);
        assertThat(revokedReason(sessions.getFirst().refreshToken())).isEqualTo("SESSION_CAP");
    }

    /** Many logins at the same instant must not leave the user above the cap. */
    @Test
    void concurrent_logins_at_the_cap_never_leave_more_than_the_cap_active() throws Exception {
        for (int round = 0; round < 3; round++) {
            String suffix = "4" + round;
            List<AuthResponse> sessions = userWithSessions(suffix, CAP);
            UUID userId = sessions.getFirst().user().id();

            runConcurrently(8, () -> login(suffix));

            assertThat(activeSessions(userId)).isEqualTo(CAP);
        }
    }

    /**
     * The lock order: a grace-window sibling takes the user lock and then revokes the oldest session
     * (cap), while a refresh rotates that very session. If rotation locked the session row before the
     * user row the two would deadlock; neither may fail with a database error.
     */
    @Test
    void a_sibling_racing_a_rotation_of_the_oldest_session_does_not_deadlock() throws Exception {
        for (int round = 0; round < 30; round++) {
            String suffix = "6" + String.format("%02d", round);
            AuthResponse first = authService.register(new RegisterRequest(
                    "09020000" + suffix, "cap" + suffix + "@novabank.vn", "Nam", PASSWORD));
            UUID userId = first.user().id();
            String replayed = first.refreshToken();
            String oldest = authService.refresh(replayed).refreshToken();   // rotates `replayed`
            authService.refresh(replayed);                                   // grace sibling
            authService.refresh(replayed);                                   // grace sibling
            assertThat(activeSessions(userId)).isEqualTo(CAP);

            List<Object> outcomes = runConcurrentlyAllowingFailure(
                    () -> authService.refresh(replayed),                     // sibling at the cap
                    () -> authService.refresh(oldest));                      // rotation of the oldest

            for (Object outcome : outcomes) {
                if (outcome instanceof Throwable failure) {
                    assertThat(failure).as("only a plain 401 is an acceptable failure")
                            .isInstanceOfSatisfying(ApiException.class,
                                    ex -> assertThat(ex.getStatus().value()).isEqualTo(401));
                }
            }
            assertThat(activeSessions(userId)).isEqualTo(CAP);
        }
    }

    private List<AuthResponse> userWithSessions(String suffix, int count) {
        List<AuthResponse> sessions = new ArrayList<>();
        sessions.add(authService.register(new RegisterRequest(
                "09020000" + suffix, "cap" + suffix + "@novabank.vn", "Nam", PASSWORD)));
        while (sessions.size() < count) {
            sessions.add(login(suffix));
        }
        return sessions;
    }

    private AuthResponse login(String suffix) {
        return authService.login(new LoginRequest("09020000" + suffix, PASSWORD));
    }

    private void runConcurrently(int threads, Callable<?> task) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    barrier.await(30, TimeUnit.SECONDS);
                    return task.call();
                }));
            }
            for (Future<?> future : futures) {
                future.get(60, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private List<Object> runConcurrentlyAllowingFailure(Callable<?>... tasks) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(tasks.length);
        ExecutorService pool = Executors.newFixedThreadPool(tasks.length);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (Callable<?> task : tasks) {
                futures.add(pool.submit(() -> {
                    barrier.await(30, TimeUnit.SECONDS);
                    return task.call();
                }));
            }
            List<Object> outcomes = new ArrayList<>();
            for (Future<?> future : futures) {
                try {
                    outcomes.add(future.get(60, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    outcomes.add(e.getCause());
                }
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    private String revokedReason(String refreshToken) {
        return jdbc.queryForObject("select revoked_reason from auth_sessions where refresh_token_hash = ?",
                String.class, jwtService.hashRefreshToken(refreshToken));
    }

    private int activeSessions(UUID userId) {
        return jdbc.queryForObject("select count(*) from auth_sessions "
                + "where user_id = ? and revoked_at is null and expires_at > now()", Integer.class, userId);
    }
}
