package com.novabank.identity.security;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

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
 * Issues RS256 access tokens and publishes the public half through
 * {@code /.well-known/jwks.json}, so the API Gateway verifies tokens without sharing secrets.
 *
 * <p>The private key comes from configuration ({@code JWT_PRIVATE_KEY}, PEM PKCS#8) when it is set:
 * the database is then neither read nor written, and production keeps no signing key at rest there.
 * Without it, dev and test keep the original behaviour - one key generated on first start and
 * stored in {@code signing_keys} - unless {@code nova.identity.jwt.generate-if-missing} is false,
 * which is what the {@code prod} profile sets: then the constructor refuses before writing.
 */
@Service
public class JwtService {

    private static final Pattern PEM_HEADER = Pattern.compile("-----BEGIN ([^-]+)-----");
    private static final String PEM_ARMOR = "-----BEGIN [^-]+-----|-----END [^-]+-----";

    private final IdentityProperties properties;
    private final RSAKey rsaJwk;
    private final RSAPublicKey publicKey;
    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;

    public JwtService(IdentityProperties properties, SigningKeyRepository signingKeyRepository) {
        this.properties = properties;
        KeyMaterial key = loadKey(properties, signingKeyRepository);
        this.publicKey = key.publicKey();
        this.rsaJwk = new RSAKey.Builder(key.publicKey())
                .privateKey(key.privateKey())
                .keyID(key.kid())
                .build();
        JWKSource<SecurityContext> jwkSource = new ImmutableJWKSet<>(new JWKSet(rsaJwk));
        this.encoder = new NimbusJwtEncoder(jwkSource);
        this.decoder = NimbusJwtDecoder.withPublicKey(publicKey)
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        this.decoder.setJwtValidator(org.springframework.security.oauth2.jwt.JwtValidators
                .createDefaultWithIssuer(properties.issuer()));
    }

    private static KeyMaterial loadKey(IdentityProperties properties, SigningKeyRepository repository) {
        String configured = properties.jwt().privateKey();
        if (configured != null && !configured.isBlank()) {
            return configuredKey(configured);
        }
        if (!properties.jwt().generateIfMissing()) {
            // fail closed, before anything is written: a key generated here would outlive the start
            // that refused to use it, and a later development start would sign with it
            throw new IllegalStateException("No JWT_PRIVATE_KEY is configured and"
                    + " nova.identity.jwt.generate-if-missing is false: refusing to generate a signing"
                    + " key. Set JWT_PRIVATE_KEY (PEM PKCS#8 RSA private key).");
        }
        SigningKey stored = repository.findFirstByOrderByCreatedAtDesc().orElse(null);
        if (stored == null) {
            stored = createAndStore(repository);
        }
        try {
            return new KeyMaterial(stored.getKid(),
                    (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
                            new X509EncodedKeySpec(Base64.getDecoder().decode(stored.getPublicKey()))),
                    (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(
                            new PKCS8EncodedKeySpec(Base64.getDecoder().decode(stored.getPrivateKey()))));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load RSA signing key", e);
        }
    }

    private static KeyMaterial configuredKey(String pem) {
        try {
            RSAPrivateKey privateKey = readPkcs8PrivateKey(pem);
            RSAPublicKey publicKey = derivePublicKey(privateKey);
            return new KeyMaterial(fingerprint(publicKey.getEncoded()), publicKey, privateKey);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load the configured JWT_PRIVATE_KEY: expected a PEM "
                    + "PKCS#8 RSA private key (openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048), "
                    + "got " + e.getMessage(), e);
        }
    }

    /** PKCS#8 only: a PKCS#1 block ("BEGIN RSA PRIVATE KEY") has a different DER layout. */
    static RSAPrivateKey readPkcs8PrivateKey(String pem) throws Exception {
        Matcher header = PEM_HEADER.matcher(pem);
        String label = header.find() ? header.group(1).trim() : "";
        if (!"PRIVATE KEY".equals(label)) {
            throw new IllegalArgumentException(label.isEmpty()
                    ? "no PEM block found"
                    : "\"" + label + "\" is not a PKCS#8 block");
        }
        byte[] der = Base64.getDecoder().decode(pem.replaceAll(PEM_ARMOR, "").replaceAll("\\s", ""));
        RSAPrivateKey key = (RSAPrivateKey) KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(der));
        if (!(key instanceof RSAPrivateCrtKey)) {
            throw new IllegalArgumentException("the key carries no public exponent");
        }
        return key;
    }

    private static RSAPublicKey derivePublicKey(RSAPrivateKey privateKey) throws Exception {
        RSAPrivateCrtKey crt = (RSAPrivateCrtKey) privateKey;
        return (RSAPublicKey) KeyFactory.getInstance("RSA")
                .generatePublic(new RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));
    }

    /**
     * Dev/test fallback. Called from the constructor, which runs before any transaction proxy exists,
     * so a {@code @Transactional} here would have no effect; {@code saveAndFlush} commits on its own.
     */
    private static SigningKey createAndStore(SigningKeyRepository repository) {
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

    private record KeyMaterial(String kid, RSAPublicKey publicKey, RSAPrivateKey privateKey) {
    }

    public record IssuedToken(String value, Instant expiresAt, long expiresInSeconds) {
    }
}
