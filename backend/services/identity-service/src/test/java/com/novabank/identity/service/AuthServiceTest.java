package com.novabank.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.novabank.identity.config.IdentityProperties;
import com.novabank.identity.domain.AuthSession;
import com.novabank.identity.domain.KycStatus;
import com.novabank.identity.domain.RevokedReason;
import com.novabank.identity.domain.Tier;
import com.novabank.identity.domain.User;
import com.novabank.identity.domain.UserStatus;
import com.novabank.identity.error.ApiException;
import com.novabank.identity.repository.AuthSessionRepository;
import com.novabank.identity.repository.UserRepository;
import com.novabank.identity.security.JwtService;
import com.novabank.identity.web.dto.AuthDtos.LoginRequest;
import com.novabank.identity.web.dto.AuthDtos.RegisterRequest;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String PASSWORD = "Nova@123456";

    @Mock
    UserRepository users;
    @Mock
    AuthSessionRepository sessions;
    @Mock
    JwtService jwtService;

    final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    final IdentityProperties properties = new IdentityProperties(
            new IdentityProperties.Jwt(Duration.ofMinutes(15), Duration.ofDays(30), null, null),
            new IdentityProperties.Refresh(Duration.ofSeconds(30)),
                new IdentityProperties.Sessions(10),
            "internal", false, "novabank-identity");

    AuthService service;
    User user;

    @BeforeEach
    void setUp() {
        service = new AuthService(users, sessions, encoder, jwtService, properties, meters);
        user = new User(UUID.randomUUID(), "0901000001", "nam@novabank.vn", "Nam",
                encoder.encode(PASSWORD), UserStatus.ACTIVE, Tier.GOLD, KycStatus.VERIFIED, Instant.now());
    }

    private void tokensCanBeIssued() {
        when(jwtService.issueAccessToken(any(), any()))
                .thenReturn(new JwtService.IssuedToken("access", Instant.now().plusSeconds(900), 900));
        when(jwtService.newRefreshToken()).thenReturn("refresh-new");
        when(jwtService.hashRefreshToken("refresh-new")).thenReturn("hash-new");
    }

    @Test
    void wrong_password_and_unknown_user_are_indistinguishable_and_issue_nothing() {
        when(users.findByPhone("0901000001")).thenReturn(Optional.of(user));
        when(users.findByPhone("0909999999")).thenReturn(Optional.empty());

        for (LoginRequest request : new LoginRequest[] {
                new LoginRequest("0901000001", "wrong-password1"),
                new LoginRequest("0909999999", PASSWORD)}) {
            assertThatThrownBy(() -> service.login(request))
                    .isInstanceOfSatisfying(ApiException.class, ex -> {
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                        assertThat(ex.getCode()).isEqualTo("invalid_credentials");
                    });
        }
        verify(sessions, never()).save(any());
    }

    @Test
    void a_suspended_user_cannot_log_in_even_with_the_right_password() {
        user.setStatus(UserStatus.SUSPENDED);
        when(users.findByPhone("0901000001")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(new LoginRequest("0901000001", PASSWORD)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("account_not_active");
                });
        verify(sessions, never()).save(any());
    }

    @Test
    void register_rejects_an_already_registered_phone() {
        when(users.existsByPhone("0901000001")).thenReturn(true);

        assertThatThrownBy(() -> service.register(
                new RegisterRequest("+84901000001", "new@novabank.vn", "Nam", PASSWORD)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("phone_already_registered"));
        verify(users, never()).save(any());
    }

    @Test
    void refresh_rejects_revoked_expired_and_unknown_tokens() {
        AuthSession revoked = new AuthSession(UUID.randomUUID(), user.getId(), "h1",
                Instant.now().plus(Duration.ofDays(1)), Instant.now());
        revoked.revoke(Instant.now(), RevokedReason.LOGOUT);
        AuthSession expired = new AuthSession(UUID.randomUUID(), user.getId(), "h2",
                Instant.now().minusSeconds(1), Instant.now().minusSeconds(60));
        when(jwtService.hashRefreshToken("revoked")).thenReturn("h1");
        when(jwtService.hashRefreshToken("expired")).thenReturn("h2");
        when(jwtService.hashRefreshToken("unknown")).thenReturn("h3");
        when(sessions.findByRefreshTokenHash("h1")).thenReturn(Optional.of(revoked));
        when(sessions.findByRefreshTokenHash("h2")).thenReturn(Optional.of(expired));
        when(sessions.findByRefreshTokenHash("h3")).thenReturn(Optional.empty());
        when(sessions.findById(revoked.getId())).thenReturn(Optional.of(revoked));

        for (String token : new String[] {"revoked", "expired", "unknown"}) {
            assertThatThrownBy(() -> service.refresh(token))
                    .isInstanceOfSatisfying(ApiException.class, ex -> {
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                        assertThat(ex.getCode()).isEqualTo("invalid_refresh_token");
                    });
        }
        // a logged-out token is reuse: the family is revoked, nothing new is issued
        verify(sessions).revokeAllActiveForUser(eq(user.getId()), any(), eq(RevokedReason.REUSE));
        verify(sessions, never()).save(any());
        assertThat(count("refresh", "failure")).isEqualTo(3.0);
    }

    @Test
    void a_wrong_password_is_counted_as_a_failed_login_and_a_good_one_as_a_success() {
        when(users.findByPhone("0901000001")).thenReturn(Optional.of(user));
        tokensCanBeIssued();

        assertThatThrownBy(() -> service.login(new LoginRequest("0901000001", "wrong-password1")))
                .isInstanceOf(ApiException.class);
        assertThat(count("login", "failure")).isEqualTo(1.0);

        service.login(new LoginRequest("0901000001", PASSWORD));

        assertThat(count("login", "success")).isEqualTo(1.0);
    }

    @Test
    void logout_revokes_the_session() {
        AuthSession session = new AuthSession(UUID.randomUUID(), user.getId(), "h1",
                Instant.now().plus(Duration.ofDays(1)), Instant.now());
        when(jwtService.hashRefreshToken("refresh")).thenReturn("h1");
        when(sessions.findByRefreshTokenHash("h1")).thenReturn(Optional.of(session));

        service.logout("refresh");

        // the revoke is a conditional UPDATE, so a row revoked meanwhile keeps its own reason
        verify(sessions).revokeIfActive(eq(session.getId()), any(), eq(RevokedReason.LOGOUT));
        verify(sessions, never()).save(any());
        assertThat(count("logout", "success")).isEqualTo(1.0);
    }

    @Test
    void the_audited_identifier_keeps_no_phone_number_or_mailbox_in_clear() {
        assertThat(AuthService.mask("0901000001")).doesNotContain("0901000001").doesNotContain("090100");
        assertThat(AuthService.mask("nam@novabank.vn")).doesNotContain("nam@novabank.vn").doesNotContain("nam@");
        assertThat(AuthService.mask(null)).isEqualTo("-");
    }

    /** A meter nobody has touched yet has no count; only the events that happened are counted. */
    private double count(String type, String result) {
        Counter counter = meters.find("auth.events").tags("type", type, "result", result).counter();
        return counter == null ? 0.0 : counter.count();
    }
}
