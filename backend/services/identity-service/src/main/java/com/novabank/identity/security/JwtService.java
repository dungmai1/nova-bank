package com.novabank.identity.security;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.novabank.identity.config.IdentityProperties;
import com.novabank.identity.domain.SigningKey;
import com.novabank.identity.domain.User;
import com.novabank.identity.repository.SigningKeyRepository;

/**
 * Issues RS256 access tokens. The RSA key pair is persisted (dev convenience) and
 * published through {@code /.well-known/jwks.json} so the API Gateway can verify tokens
 * without sharing secrets.
 */
@Service
public class JwtService {

    private final IdentityProperties properties;
    private final RSAKey rsaJwk;
    private final RSAPublicKey publicKey;
    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;

    public JwtService(IdentityProperties properties, SigningKeyRepository signingKeyRepository) {
        this.properties = properties;
        SigningKey stored = signingKeyRepository.findFirstByOrderByCreatedAtDesc().orElse(null);
        if (stored == null) {
            stored = createAndStore(signingKeyRepository);
        }
        try {
            byte[] publicBytes = Base64.getDecoder().decode(stored.getPublicKey());
            byte[] privateBytes = Base64.getDecoder().decode(stored.getPrivateKey());
            this.publicKey = (RSAPublicKey) java.security.KeyFactory.getInstance("RSA")
                    .generatePublic(new java.security.spec.X509EncodedKeySpec(publicBytes));
            RSAPrivateKey privateKey = (RSAPrivateKey) java.security.KeyFactory.getInstance("RSA")
                    .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(privateBytes));
            this.rsaJwk = new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyID(stored.getKid())
                    .build();
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load RSA signing key", e);
        }
        JWKSource<SecurityContext> jwkSource = new ImmutableJWKSet<>(new JWKSet(rsaJwk));
        this.encoder = new NimbusJwtEncoder(jwkSource);
        this.decoder = NimbusJwtDecoder.withPublicKey(publicKey)
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        this.decoder.setJwtValidator(org.springframework.security.oauth2.jwt.JwtValidators
                .createDefaultWithIssuer(properties.issuer()));
    }

    @Transactional
    protected SigningKey createAndStore(SigningKeyRepository repository) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            String kid = fingerprint(pair.getPublic().getEncoded());
            SigningKey key = new SigningKey(
                    kid,
                    Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()),
                    Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),
                    Instant.now());
            return repository.saveAndFlush(key);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA is not available", e);
        }
    }

    public IssuedToken issueAccessToken(User user, Instant now) {
        Instant expiresAt = now.plus(properties.jwt().accessTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim("phone", user.getPhone())
                .claim("name", user.getFullName())
                .claim("roles", List.of("USER"))
                .claim("tier", user.getTier().name())
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(rsaJwk.getKeyID()).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, expiresAt, properties.jwt().accessTtl().toSeconds());
    }

    public String newRefreshToken() {
        byte[] bytes = new byte[32];
        new java.security.SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashRefreshToken(String refreshToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(refreshToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public NimbusJwtDecoder decoder() {
        return decoder;
    }

    public RSAPublicKey publicKey() {
        return publicKey;
    }

    public java.util.Map<String, Object> jwks() {
        return new JWKSet(rsaJwk.toPublicJWK()).toJSONObject();
    }

    private static String fingerprint(byte[] encoded) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(encoded);
            return HexFormat.of().formatHex(hash).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record IssuedToken(String value, Instant expiresAt, long expiresInSeconds) {
    }
}
