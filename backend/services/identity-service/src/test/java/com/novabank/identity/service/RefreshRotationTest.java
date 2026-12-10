package com.novabank.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.novabank.identity.domain.AuthSession;
import com.novabank.identity.error.ApiException;
import com.novabank.identity.repository.AuthSessionRepository;
import com.novabank.identity.security.JwtService;
import com.novabank.identity.web.dto.AuthDtos.AuthResponse;
import com.novabank.identity.web.dto.AuthDtos.LoginRequest;
import com.novabank.identity.web.dto.AuthDtos.RegisterRequest;

/**
 * Refresh rotation on a real PostgreSQL container: the rotation is one conditional UPDATE, so two
 * refreshes of the same token cannot both rotate it, a client that does refresh twice in a row
 * (two tabs) is served by the grace window instead of losing the family, and a token presented
 * after that window (or after a logout) is reuse: every still-active session of the user is
 * revoked and the revoke survives the 401 that ends the request.
 *
 * <p>Docker must be reachable; without it the class is skipped, like the wallet money test.
 */
@SpringBootTest(
        properties = {
                "nova.identity.demo-seed=false",
                // the purge must not delete the rows these tests look at
                "nova.identity.session-purge-interval-ms=3600000"
        })
@Testcontainers(disabledWithoutDocker = true)
class RefreshRotationTest {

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
    JwtService jwtService;
    @Autowired
    SessionPurge sessionPurge;
    @Autowired
    JdbcTemplate jdbc;
    /** Lets one test return a session read before a concurrent revoke, without waiting for a race. */
    @MockitoSpyBean
    AuthSessionRepository sessions;

    /**
     * Two tabs refresh at the same instant. Both get a usable token pair (that is what a client
     * does today), and the presented session was rotated exactly once: the loser of the race saw
     * the already-revoked row and took the grace path instead of rotating it a second time.
     */
    @Test
    void two_concurrent_refreshes_of_one_token_both_succeed_and_rotate_it_once() throws Exception {
        AuthResponse registration = register("1");
        UUID userId = registration.user().id();
        String token = registration.refreshToken();
        int rounds = 8;

        for (int round = 0; round < rounds; round++) {
            UUID presented = sessionId(token);

            List<AuthResponse> responses = refreshConcurrently(token);

            assertThat(responses).extracting(AuthResponse::refreshToken)
                    .doesNotContain(token)
                    .doesNotHaveDuplicates();
            Map<String, Object> rotated = row(presented);
            assertThat(rotated.get("revoked_at")).isNotNull();
            assertThat(rotated.get("revoked_reason")).isEqualTo("ROTATED");
            // nothing was logged out: the winner's session and the sibling both work
            assertThat(usableSessions(userId)).isEqualTo(round + 2);
            token = responses.getFirst().refreshToken();
        }
    }

    /** A client that reuses the token it just rotated is inside the grace window: no logout. */
    @Test
    void a_replay_inside_the_grace_window_issues_a_sibling_and_keeps_the_family() {
        AuthResponse registration = register("2");
        String token = registration.refreshToken();

        AuthResponse rotated = authService.refresh(token);
        AuthResponse sibling = authService.refresh(token);

        assertThat(sibling.refreshToken()).isNotEqualTo(rotated.refreshToken());
        assertThat(usableSessions(registration.user().id())).isEqualTo(2);
        assertThat(row(sessionId(token)).get("revoked_reason")).isEqualTo("ROTATED");
    }

    /** Past the grace window the same token is reuse: the whole family dies and the 401 sticks. */
    @Test
    void a_replay_after_the_grace_window_revokes_every_active_session() {
        AuthResponse registration = register("3");
        UUID userId = registration.user().id();
        String token = registration.refreshToken();
        String rotated = authService.refresh(token).refreshToken();
        jdbc.update("update auth_sessions set revoked_at = now() - interval '1 hour' where id = ?",
                sessionId(token));

        assertThatThrownBy(() -> authService.refresh(token))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(401);
                    assertThat(ex.getCode()).isEqualTo("invalid_refresh_token");
                });

        // read outside the failed request's transaction: the family revoke was committed
        assertThat(usableSessions(userId)).isZero();
        assertThat(row(sessionId(rotated)).get("revoked_reason")).isEqualTo("REUSE");
        assertThat(row(sessionId(token)).get("revoked_reason")).isEqualTo("ROTATED");
    }

    /** A logout is not a rotation, so its token is reuse at once, grace window or not. */
    @Test
    void a_replay_of_a_logged_out_token_revokes_the_family_and_the_revoke_persists() {
        AuthResponse registration = register("4");
        UUID userId = registration.user().id();
        String loggedOut = authService.refresh(registration.refreshToken()).refreshToken();
        // a second device, logged in on its own
        String secondDevice = authService.login(
                new LoginRequest(registration.user().phone(), PASSWORD)).refreshToken();

        authService.logout(loggedOut);
        assertThatThrownBy(() -> authService.refresh(loggedOut))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("invalid_refresh_token"));

        assertThat(usableSessions(userId)).isZero();
        assertThat(row(sessionId(secondDevice)).get("revoked_reason")).isEqualTo("REUSE");
        assertThat(row(sessionId(loggedOut)).get("revoked_reason")).isEqualTo("LOGOUT");
    }

    /** An expired token is simply invalid: no family revoke, the other session keeps working. */
    @Test
    void an_expired_token_is_a_plain_401_and_does_not_revoke_the_family() {
        AuthResponse registration = register("5");
        UUID userId = registration.user().id();
        String token = registration.refreshToken();
        String rotated = authService.refresh(token).refreshToken();
        jdbc.update("update auth_sessions set expires_at = now() - interval '1 second' where id = ?",
                sessionId(token));

        assertThatThrownBy(() -> authService.refresh(token))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(401);
                    assertThat(ex.getCode()).isEqualTo("invalid_refresh_token");
                });

        assertThat(usableSessions(userId)).isEqualTo(1);
        assertThat(row(sessionId(rotated)).get("revoked_reason")).isNull();
    }

    /** The purge frees what can no longer be replayed, and nothing that still can. */
    @Test
    void the_purge_deletes_expired_sessions_and_keeps_revoked_ones_still_inside_their_lifetime() {
        AuthResponse registration = register("6");
        String token = registration.refreshToken();
        UUID revoked = sessionId(token);
        UUID expired = sessionId(authService.refresh(token).refreshToken());
        jdbc.update("update auth_sessions set expires_at = now() - interval '1 second' where id = ?",
                expired);

        sessionPurge.purge();

        assertThat(exists(expired)).isFalse();
        assertThat(exists(revoked)).isTrue();
    }

    /**
     * The rotation must trust the row, not the entity it read a moment ago: here the row is revoked
     * behind the caller's back, exactly what the losing refresh sees after the winner commits. A
     * rotation that ignored the row count would hand out a token for a revoked session.
     */
    @Test
    void a_rotation_whose_row_was_revoked_in_the_meantime_issues_nothing() {
        AuthResponse registration = register("7");
        UUID userId = registration.user().id();
        String token = registration.refreshToken();
        String rotated = authService.refresh(token).refreshToken();
        UUID presented = sessionId(token);
        jdbc.update("update auth_sessions set revoked_at = now() - interval '1 hour' where id = ?",
                presented);
        AuthSession seenBeforeTheRevoke = new AuthSession(presented, userId,
                jwtService.hashRefreshToken(token), java.time.Instant.now().plusSeconds(3600),
                java.time.Instant.now());
        doReturn(java.util.Optional.of(seenBeforeTheRevoke))
                .when(sessions).findByRefreshTokenHash(jwtService.hashRefreshToken(token));

        assertThatThrownBy(() -> authService.refresh(token))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("invalid_refresh_token"));

        assertThat(usableSessions(userId)).isZero();
        assertThat(row(sessionId(rotated)).get("revoked_reason")).isEqualTo("REUSE");
    }

    /**
     * A rotated token must not outlive the family it belongs to. An attacker refreshes a stolen
     * token and rotates the result, so the newest session is its own; the victim then presents the
     * stolen token past the grace window, which revokes everything. The attacker's older token is
     * still inside its own grace window, but the successor it would claim a sibling from is dead:
     * that is reuse, not a second chance.
     */
    @Test
    void a_grace_sibling_is_refused_when_reuse_already_revoked_its_successor() {
        AuthResponse registration = register("8");
        UUID userId = registration.user().id();
        String stolen = registration.refreshToken();
        String attackerFirst = authService.refresh(stolen).refreshToken();
        String attackerSecond = authService.refresh(attackerFirst).refreshToken();
        // the victim comes back with the stolen token after the grace window
        jdbc.update("update auth_sessions set revoked_at = now() - interval '1 hour' where id = ?",
                sessionId(stolen));

        assertThatThrownBy(() -> authService.refresh(stolen))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(401);
                    assertThat(ex.getCode()).isEqualTo("invalid_refresh_token");
                });
        assertThat(usableSessions(userId)).isZero();

        // seconds after its own rotation, so inside the grace window: still refuse and stay revoked
        assertThatThrownBy(() -> authService.refresh(attackerFirst))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(401);
                    assertThat(ex.getCode()).isEqualTo("invalid_refresh_token");
                });
        assertThat(usableSessions(userId)).isZero();
        assertThat(row(sessionId(attackerSecond)).get("revoked_reason")).isEqualTo("REUSE");
    }

    /** One rotation buys one sibling: a second replay inside the same grace window is reuse. */
    @Test
    void a_second_replay_inside_the_grace_window_is_reuse_and_revokes_the_family() {
        AuthResponse registration = register("9");
        UUID userId = registration.user().id();
        String token = registration.refreshToken();
        String rotated = authService.refresh(token).refreshToken();
        authService.refresh(token);

        assertThatThrownBy(() -> authService.refresh(token))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(401);
                    assertThat(ex.getCode()).isEqualTo("invalid_refresh_token");
                });

        assertThat(usableSessions(userId)).isZero();
        assertThat(row(sessionId(rotated)).get("revoked_reason")).isEqualTo("REUSE");
        assertThat(row(sessionId(token)).get("revoked_reason")).isEqualTo("ROTATED");
    }

    /**
     * A logout does not rewrite the reason of a row it did not revoke. The row was rotated behind
     * the logout's read (the same token was in two places at once); a full-row save would turn
     * ROTATED into LOGOUT, and reuse detection reads that reason.
     */
    @Test
    void a_logout_of_a_session_rotated_behind_its_read_keeps_the_rotation_reason() {
        AuthResponse registration = register("10");
        UUID userId = registration.user().id();
        String token = registration.refreshToken();
        UUID sessionId = sessionId(token);
        AuthSession readBeforeTheRotation = new AuthSession(sessionId, userId,
                jwtService.hashRefreshToken(token), java.time.Instant.now().plusSeconds(3600),
                java.time.Instant.now());
        authService.refresh(token);
        doReturn(java.util.Optional.of(readBeforeTheRotation))
                .when(sessions).findByRefreshTokenHash(jwtService.hashRefreshToken(token));

        authService.logout(token);

        assertThat(row(sessionId).get("revoked_reason")).isEqualTo("ROTATED");
    }

    /**
     * A user who is no longer active cannot refresh, and the refusal must not spend the token: the
     * row stays usable so an account that is re-activated does not lose its sessions.
     */
    @Test
    void an_inactive_user_refresh_is_a_403_that_leaves_the_session_untouched() {
        AuthResponse registration = register("11");
        UUID userId = registration.user().id();
        String token = registration.refreshToken();
        jdbc.update("update users set status = 'SUSPENDED' where id = ?", userId);

        assertThatThrownBy(() -> authService.refresh(token))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(403);
                    assertThat(ex.getCode()).isEqualTo("account_not_active");
                });

        assertThat(row(sessionId(token)).get("revoked_at")).isNull();
        assertThat(usableSessions(userId)).isEqualTo(1);
    }

    /**
     * Reuse ends the sessions that still work. A session already past its expiry is dead evidence,
     * not a live one: revoking it would overwrite its history with a reason that was never true.
     */
    @Test
    void reuse_revokes_only_sessions_that_still_work() {
        AuthResponse registration = register("12");
        String loggedOut = registration.refreshToken();
        String secondDevice = authService.login(
                new LoginRequest(registration.user().phone(), PASSWORD)).refreshToken();
        UUID expired = sessionId(secondDevice);
        jdbc.update("update auth_sessions set expires_at = now() - interval '1 second' where id = ?",
                expired);
        authService.logout(loggedOut);

        assertThatThrownBy(() -> authService.refresh(loggedOut))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("invalid_refresh_token"));

        assertThat(row(expired).get("revoked_reason")).isNull();
    }

    private AuthResponse register(String suffix) {
        return authService.register(new RegisterRequest(
                "09010001" + suffix, "refresh" + suffix + "@novabank.vn", "Nam", PASSWORD));
    }

    /** Two refreshes with the same token, released together: the race the rotation has to survive. */
    private List<AuthResponse> refreshConcurrently(String token) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<AuthResponse> refresh = () -> {
                barrier.await(10, TimeUnit.SECONDS);
                return authService.refresh(token);
            };
            Future<AuthResponse> first = pool.submit(refresh);
            Future<AuthResponse> second = pool.submit(refresh);
            return List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    private UUID sessionId(String refreshToken) {
        return jdbc.queryForObject("select id from auth_sessions where refresh_token_hash = ?",
                UUID.class, jwtService.hashRefreshToken(refreshToken));
    }

    private Map<String, Object> row(UUID sessionId) {
        return jdbc.queryForMap("select revoked_at, revoked_reason from auth_sessions where id = ?",
                sessionId);
    }

    private int usableSessions(UUID userId) {
        return jdbc.queryForObject("select count(*) from auth_sessions "
                + "where user_id = ? and revoked_at is null and expires_at > now()", Integer.class, userId);
    }

    private boolean exists(UUID sessionId) {
        return jdbc.queryForObject("select count(*) from auth_sessions where id = ?", Integer.class,
                sessionId) > 0;
    }
}
