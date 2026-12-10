package com.novabank.identity.service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.identity.config.IdentityProperties;
import com.novabank.identity.domain.AuthSession;
import com.novabank.identity.domain.KycStatus;
import com.novabank.identity.domain.RevokedReason;
import com.novabank.identity.domain.Tier;
import com.novabank.identity.domain.User;
import com.novabank.identity.domain.UserStatus;
import com.novabank.identity.error.ApiException;
import com.novabank.identity.error.ReuseDetectedException;
import com.novabank.identity.repository.AuthSessionRepository;
import com.novabank.identity.repository.UserRepository;
import com.novabank.identity.security.JwtService;
import com.novabank.identity.web.dto.AuthDtos.AuthResponse;
import com.novabank.identity.web.dto.AuthDtos.InternalUserView;
import com.novabank.identity.web.dto.AuthDtos.LoginRequest;
import com.novabank.identity.web.dto.AuthDtos.RegisterRequest;
import com.novabank.identity.web.dto.AuthDtos.UserView;

import io.micrometer.core.instrument.MeterRegistry;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /** Every authentication attempt lands here; a dashboard and an operator read it. */
    private static final String AUTH_EVENTS = "auth.events";

    private final UserRepository users;
    private final AuthSessionRepository sessions;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final IdentityProperties properties;
    private final MeterRegistry meterRegistry;

    public AuthService(UserRepository users, AuthSessionRepository sessions, PasswordEncoder passwordEncoder,
                       JwtService jwtService, IdentityProperties properties, MeterRegistry meterRegistry) {
        this.users = users;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String phone = normalizePhone(request.phone());
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByPhone(phone)) {
            throw ApiException.conflict("phone_already_registered", "Phone number is already registered");
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("email_already_registered", "Email is already registered");
        }
        Instant now = Instant.now();
        User user = new User(
                UUID.randomUUID(),
                phone,
                email,
                request.fullName().trim(),
                passwordEncoder.encode(request.password()),
                UserStatus.ACTIVE,
                Tier.STANDARD,
                KycStatus.VERIFIED,
                now);
        users.save(user);
        audit("register", "success", null, phone);
        return issue(user, now);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String identifier = request.identifier().trim();
        User user = (identifier.contains("@")
                ? users.findByEmailIgnoreCase(identifier)
                : users.findByPhone(normalizePhone(identifier)))
                .orElseThrow(() -> rejected("login", "unknown_identifier", identifier,
                        ApiException.unauthorized("invalid_credentials", "Invalid credentials")));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw rejected("login", "wrong_password", identifier,
                    ApiException.unauthorized("invalid_credentials", "Invalid credentials"));
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw rejected("login", "account_not_active", identifier,
                    ApiException.forbidden("account_not_active", "Account is not active"));
        }
        AuthResponse response = issue(user, Instant.now());
        audit("login", "success", null, user.getPhone());
        return response;
    }

    /**
     * Rotation is one conditional UPDATE (see {@code AuthSessionRepository#rotateIfActive}), so two
     * refreshes of one token cannot both rotate it, and the row records which session it was
     * exchanged for. The loser of that race, and any client that presents a token it already
     * rotated, lands in {@link #refreshRevokedSession}: a rotation younger than the grace window is
     * a client refreshing twice, and gets the one sibling that rotation allows, as long as the
     * successor it produced still works. Anything else is reuse and ends every session the user
     * still holds.
     *
     * <p>{@code noRollbackFor}: the 401 that reports reuse must not undo the family revoke; the
     * caller sees the refusal, the database keeps the revoke. Every other refusal, the 403 for an
     * inactive account included, rolls back, so a refused refresh consumes nothing.
     */
    @Transactional(noRollbackFor = ReuseDetectedException.class)
    public AuthResponse refresh(String refreshToken) {
        AuthSession session = sessions.findByRefreshTokenHash(jwtService.hashRefreshToken(refreshToken))
                .orElseThrow(() -> rejected("refresh", "unknown_token", null,
                        invalidRefreshToken()));
        if (!session.getExpiresAt().isAfter(Instant.now())) {
            throw rejected("refresh", "expired_or_revoked", null, invalidRefreshToken());
        }
        // Before any session row is locked (rotation, family revoke, cap): one lock order everywhere.
        users.findByIdForUpdate(session.getUserId());
        // only now: waiting for the lock can take a while, and grace and expiry compare to now
        Instant now = Instant.now();
        if (session.getRevokedAt() != null) {
            return refreshRevokedSession(session.getId(), now);
        }
        // the user row is locked: its status is read before anything is consumed
        User user = activeUser(session.getUserId());
        UUID successorId = UUID.randomUUID();
        if (sessions.rotateIfActive(session.getId(), now, RevokedReason.ROTATED, successorId) != 1) {
            // another refresh of the same token rotated the row first
            return refreshRevokedSession(session.getId(), now);
        }
        return issue(user, now, successorId);
    }

    /**
     * The token is already revoked. Inside the grace window a rotation is a client that asked twice
     * (two tabs): it gets the one sibling that rotation allows, and only while the session the
     * rotation produced still works - a successor killed by a family revoke means the family is
     * gone, so the token is reuse, not a second chance. Logout, family revoke, a row rotated before
     * successors were recorded, a token whose sibling is already spent, and any older rotation are
     * reuse.
     */
    private AuthResponse refreshRevokedSession(UUID sessionId, Instant now) {
        AuthSession session = sessions.findById(sessionId)
                .orElseThrow(() -> rejected("refresh", "unknown_token", null, invalidRefreshToken()));
        if (session.getRevokedReason() == RevokedReason.SESSION_CAP) {
            // pushed out by the cap when another device logged in: that device is gone, nobody is attacked
            throw rejected("refresh", "session_cap_revoked", null, invalidRefreshToken());
        }
        Instant revokedAt = session.getRevokedAt();
        boolean rotatedRecently = revokedAt != null
                && session.getRevokedReason() == RevokedReason.ROTATED
                && revokedAt.plus(properties.refresh().reuseGrace()).isAfter(now);
        if (rotatedRecently) {
            // the user row is locked: an inactive account must not spend the sibling either
            User user = activeUser(session.getUserId());
            if (successorStillWorks(session, now) && sessions.claimGrace(sessionId, now) == 1) {
                audit("refresh", "success", "reuse_within_grace", null);
                return issue(user, now);
            }
        }
        sessions.revokeAllActiveForUser(session.getUserId(), now, RevokedReason.REUSE);
        throw rejected("refresh", "reuse_detected", null, new ReuseDetectedException());
    }

    /**
     * A sibling is only a sibling of something: if the session this rotation produced is gone or
     * dead, nothing proves the family is intact, and an old row (no successor recorded) never
     * passes.
     */
    private boolean successorStillWorks(AuthSession rotated, Instant now) {
        UUID successorId = rotated.getSuccessorId();
        if (successorId == null) {
            return false;
        }
        return sessions.findById(successorId)
                .filter(successor -> successor.getRevokedAt() == null
                        && successor.getExpiresAt().isAfter(now))
                .isPresent();
    }

    private User activeUser(UUID userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> rejected("refresh", "user_missing", null, invalidRefreshToken()));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw rejected("refresh", "account_not_active", null,
                    ApiException.forbidden("account_not_active", "Account is not active"));
        }
        return user;
    }

    private static ApiException invalidRefreshToken() {
        return ApiException.unauthorized("invalid_refresh_token", "Refresh token is invalid or expired");
    }

    /**
     * A logout revokes the row if it is still active and changes nothing otherwise: a row revoked
     * behind this read (a rotation, the cap) keeps the reason that says what really happened.
     */
    @Transactional
    public void logout(String refreshToken) {
        sessions.findByRefreshTokenHash(jwtService.hashRefreshToken(refreshToken))
                .ifPresent(session -> {
                    sessions.revokeIfActive(session.getId(), Instant.now(), RevokedReason.LOGOUT);
                    audit("logout", "success", null, null);
                });
    }

    @Transactional(readOnly = true)
    public UserView me(UUID userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> ApiException.notFound("user_not_found", "User not found"));
        return toView(user);
    }

    @Transactional(readOnly = true)
    public InternalUserView internalByPhone(String phone) {
        User user = users.findByPhone(normalizePhone(phone))
                .orElseThrow(() -> ApiException.notFound("user_not_found", "No user with this phone"));
        return toInternalView(user);
    }

    @Transactional(readOnly = true)
    public InternalUserView internalById(UUID userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> ApiException.notFound("user_not_found", "User not found"));
        return toInternalView(user);
    }

    private ApiException rejected(String type, String reason, String identifier, ApiException failure) {
        audit(type, "failure", reason, identifier);
        return failure;
    }

    /**
     * One counter and one log line per authentication event: what happened, to whom (masked), why.
     * Never the password or the token, and never a phone number or e-mail in clear.
     */
    private void audit(String type, String result, String reason, String identifier) {
        meterRegistry.counter(AUTH_EVENTS, "type", type, "result", result).increment();
        log.info("auth.event type={} result={} reason={} identifier={}",
                type, result, reason == null ? "-" : reason, mask(identifier));
    }

    static String mask(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return "-";
        }
        int at = identifier.indexOf('@');
        if (at > 0) {
            return identifier.charAt(0) + "***" + identifier.substring(at);
        }
        return identifier.length() <= 4 ? "****" : "****" + identifier.substring(identifier.length() - 4);
    }

    /**
     * Keeps the user at or below the session cap, counting the session about to be inserted. Runs in
     * the caller's transaction, under the user row lock, so concurrent logins cannot all see room.
     */
    private void enforceSessionCap(UUID userId, Instant now) {
        int cap = properties.sessions().maxPerUser();
        if (cap <= 0) {
            return;
        }
        users.findByIdForUpdate(userId);
        List<AuthSession> active = sessions.findActiveOldestFirst(userId, now);
        int surplus = active.size() - cap + 1;
        for (int i = 0; i < surplus; i++) {
            if (sessions.revokeIfActive(active.get(i).getId(), now, RevokedReason.SESSION_CAP) == 1) {
                audit("session_cap", "revoked", null, null);
            }
        }
    }

    private AuthResponse issue(User user, Instant now) {
        return issue(user, now, UUID.randomUUID());
    }

    /** The caller already holds the session id: rotation records it as the successor before insert. */
    private AuthResponse issue(User user, Instant now, UUID sessionId) {
        enforceSessionCap(user.getId(), now);
        JwtService.IssuedToken access = jwtService.issueAccessToken(user, now);
        String refreshToken = jwtService.newRefreshToken();
        AuthSession session = new AuthSession(
                sessionId,
                user.getId(),
                jwtService.hashRefreshToken(refreshToken),
                now.plus(properties.jwt().refreshTtl()),
                now);
        sessions.save(session);
        return new AuthResponse(access.value(), refreshToken, "Bearer", access.expiresInSeconds(), toView(user));
    }

    private static String normalizePhone(String phone) {
        String normalized = phone == null ? "" : phone.replaceAll("[\\s.-]", "");
        if (normalized.startsWith("+84")) {
            return "0" + normalized.substring(3);
        }
        return normalized;
    }

    private static UserView toView(User user) {
        return new UserView(user.getId(), user.getPhone(), user.getEmail(), user.getFullName(),
                user.getStatus().name(), user.getTier().name(), user.getKycStatus().name(), user.getCreatedAt());
    }

    private static InternalUserView toInternalView(User user) {
        return new InternalUserView(user.getId(), user.getPhone(), user.getFullName(),
                user.getStatus().name(), user.getTier().name(), user.getKycStatus().name(), user.getCreatedAt());
    }
}
