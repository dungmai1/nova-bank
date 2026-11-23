package com.novabank.identity.service;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.identity.config.IdentityProperties;
import com.novabank.identity.domain.AuthSession;
import com.novabank.identity.domain.KycStatus;
import com.novabank.identity.domain.Tier;
import com.novabank.identity.domain.User;
import com.novabank.identity.domain.UserStatus;
import com.novabank.identity.error.ApiException;
import com.novabank.identity.repository.AuthSessionRepository;
import com.novabank.identity.repository.UserRepository;
import com.novabank.identity.security.JwtService;
import com.novabank.identity.web.dto.AuthDtos.AuthResponse;
import com.novabank.identity.web.dto.AuthDtos.InternalUserView;
import com.novabank.identity.web.dto.AuthDtos.LoginRequest;
import com.novabank.identity.web.dto.AuthDtos.RegisterRequest;
import com.novabank.identity.web.dto.AuthDtos.UserView;

@Service
public class AuthService {

    private final UserRepository users;
    private final AuthSessionRepository sessions;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final IdentityProperties properties;

    public AuthService(UserRepository users, AuthSessionRepository sessions, PasswordEncoder passwordEncoder,
                       JwtService jwtService, IdentityProperties properties) {
        this.users = users;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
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
        return issue(user, now);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String identifier = request.identifier().trim();
        User user = (identifier.contains("@")
                ? users.findByEmailIgnoreCase(identifier)
                : users.findByPhone(normalizePhone(identifier)))
                .orElseThrow(() -> ApiException.unauthorized("invalid_credentials",
                        "Invalid credentials"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("invalid_credentials", "Invalid credentials");
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw ApiException.forbidden("account_not_active", "Account is not active");
        }
        return issue(user, Instant.now());
    }

    @Transactional
    public AuthResponse refresh(String refreshToken) {
        String hash = jwtService.hashRefreshToken(refreshToken);
        AuthSession session = sessions.findByRefreshTokenHash(hash)
                .orElseThrow(() -> ApiException.unauthorized("invalid_refresh_token",
                        "Refresh token is invalid or expired"));
        Instant now = Instant.now();
        if (!session.isUsable(now)) {
            throw ApiException.unauthorized("invalid_refresh_token", "Refresh token is invalid or expired");
        }
        User user = users.findById(session.getUserId())
                .orElseThrow(() -> ApiException.unauthorized("invalid_refresh_token", "User no longer exists"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw ApiException.forbidden("account_not_active", "Account is not active");
        }
        session.revoke(now);
        sessions.save(session);
        return issue(user, now);
    }

    @Transactional
    public void logout(String refreshToken) {
        sessions.findByRefreshTokenHash(jwtService.hashRefreshToken(refreshToken))
                .ifPresent(session -> {
                    session.revoke(Instant.now());
                    sessions.save(session);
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

    private AuthResponse issue(User user, Instant now) {
        JwtService.IssuedToken access = jwtService.issueAccessToken(user, now);
        String refreshToken = jwtService.newRefreshToken();
        AuthSession session = new AuthSession(
                UUID.randomUUID(),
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
