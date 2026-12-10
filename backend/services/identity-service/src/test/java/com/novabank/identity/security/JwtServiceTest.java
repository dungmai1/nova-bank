package com.novabank.identity.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.novabank.identity.config.IdentityProperties;
import com.novabank.identity.domain.KycStatus;
import com.novabank.identity.domain.SigningKey;
import com.novabank.identity.domain.Tier;
import com.novabank.identity.domain.User;
import com.novabank.identity.domain.UserStatus;
import com.novabank.identity.repository.SigningKeyRepository;

class JwtServiceTest {

    @Test
    void issues_a_verifiable_rs256_token_and_publishes_jwks() {
        SigningKeyRepository repository = mock(SigningKeyRepository.class);
        when(repository.findFirstByOrderByCreatedAtDesc()).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        IdentityProperties properties = new IdentityProperties(
                new IdentityProperties.Jwt(Duration.ofMinutes(15), Duration.ofDays(30), null, null),
                new IdentityProperties.Refresh(Duration.ofSeconds(30)),
                new IdentityProperties.Sessions(10),
                "internal-token", false, "novabank-identity");
        JwtService jwtService = new JwtService(properties, repository);

        User user = new User(UUID.randomUUID(), "0901000001", "nam@novabank.vn", "Nguyễn Văn Nam",
                "hash", UserStatus.ACTIVE, Tier.GOLD, KycStatus.VERIFIED, Instant.now());
        JwtService.IssuedToken issued = jwtService.issueAccessToken(user, Instant.now());

        var decoded = jwtService.decoder().decode(issued.value());
        assertThat(decoded.getSubject()).isEqualTo(user.getId().toString());
        assertThat(decoded.getClaimAsString("phone")).isEqualTo("0901000001");
        assertThat(decoded.getClaimAsString("name")).isEqualTo("Nguyễn Văn Nam");
        assertThat(decoded.getClaimAsStringList("roles")).containsExactly("USER");
        assertThat(issued.expiresInSeconds()).isEqualTo(900);

        var jwks = jwtService.jwks();
        assertThat(jwks).containsKey("keys");
        assertThat(jwks.get("keys").toString()).contains("RSA");
    }

    @Test
    void hashes_refresh_tokens_with_sha256() {
        SigningKeyRepository repository = mock(SigningKeyRepository.class);
        when(repository.findFirstByOrderByCreatedAtDesc()).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        JwtService jwtService = new JwtService(new IdentityProperties(
                new IdentityProperties.Jwt(Duration.ofMinutes(15), Duration.ofDays(30), null, null),
                new IdentityProperties.Refresh(Duration.ofSeconds(30)),
                new IdentityProperties.Sessions(10),
                "internal-token", false, "novabank-identity"), repository);

        String token = jwtService.newRefreshToken();
        String hash = jwtService.hashRefreshToken(token);

        assertThat(hash).hasSize(64).isNotEqualTo(token);
        assertThat(jwtService.hashRefreshToken(token)).isEqualTo(hash);
    }
}
