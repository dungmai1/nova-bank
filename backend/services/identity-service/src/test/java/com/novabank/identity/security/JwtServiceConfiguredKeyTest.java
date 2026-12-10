package com.novabank.identity.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.novabank.identity.config.IdentityProperties;
import com.novabank.identity.domain.KycStatus;
import com.novabank.identity.domain.Tier;
import com.novabank.identity.domain.User;
import com.novabank.identity.domain.UserStatus;
import com.novabank.identity.repository.SigningKeyRepository;

/**
 * With {@code nova.identity.jwt.private-key} (env {@code JWT_PRIVATE_KEY}) the signing key comes from
 * configuration: the database is neither read nor written and the public half derived from the
 * configured key is what {@code /.well-known/jwks.json} publishes, so a gateway can verify tokens
 * signed with it. Without the property, {@link JwtServiceTest} keeps the generate-and-store path.
 */
class JwtServiceConfiguredKeyTest {

    @Test
    void a_configured_pem_signs_and_its_public_half_is_published_without_touching_the_database()
            throws Exception {
        RSAPrivateCrtKey configured = (RSAPrivateCrtKey) rsaKeyPair().getPrivate();
        RSAPublicKey expected = derivePublicKey(configured);
        SigningKeyRepository repository = mock(SigningKeyRepository.class);
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        JwtService jwtService = new JwtService(
                propertiesWithKey(pem(configured)), repository);

        verifyNoInteractions(repository);

        User user = new User(UUID.randomUUID(), "0901000001", "nam@novabank.vn", "Nguyễn Văn Nam",
                "hash", UserStatus.ACTIVE, Tier.GOLD, KycStatus.VERIFIED, Instant.now());
        JwtService.IssuedToken issued = jwtService.issueAccessToken(user, Instant.now());

        RSAKey published = (RSAKey) JWKSet.parse(jwtService.jwks()).getKeys().getFirst();
        assertThat(published.toRSAPublicKey()).isEqualTo(expected);
        assertThat(published.getKeyID()).isEqualTo(fingerprint(expected.getEncoded()));

        NimbusJwtDecoder viaJwks = NimbusJwtDecoder.withPublicKey(published.toRSAPublicKey())
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        viaJwks.setJwtValidator(JwtValidators.createDefaultWithIssuer("novabank-identity"));
        assertThat(viaJwks.decode(issued.value()).getSubject()).isEqualTo(user.getId().toString());
    }

    /** A PKCS#1 PEM ("BEGIN RSA PRIVATE KEY") and a broken one must fail loudly, not sign garbage. */
    @Test
    void a_key_that_is_not_a_pkcs8_rsa_private_key_is_refused() {
        for (String pem : new String[] {"-----BEGIN RSA PRIVATE KEY-----\nMIIB\n-----END RSA PRIVATE KEY-----",
                "-----BEGIN PRIVATE KEY-----\nnot base64\n-----END PRIVATE KEY-----"}) {
            assertThatThrownBy(() -> new JwtService(propertiesWithKey(pem), mock(SigningKeyRepository.class)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("JWT_PRIVATE_KEY");
        }
    }

    private static IdentityProperties propertiesWithKey(String pem) {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("nova.identity.issuer", "novabank-identity")
                .withProperty("nova.identity.jwt.private-key", pem);
        return Binder.get(environment)
                .bind("nova.identity", Bindable.of(IdentityProperties.class))
                .get();
    }

    private static KeyPair rsaKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static RSAPublicKey derivePublicKey(RSAPrivateCrtKey key) throws Exception {
        return (RSAPublicKey) java.security.KeyFactory.getInstance("RSA").generatePublic(
                new RSAPublicKeySpec(key.getModulus(), key.getPublicExponent()));
    }

    private static String pem(RSAPrivateCrtKey key) {
        return "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(key.getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
    }

    private static String fingerprint(byte[] publicKey) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(publicKey))
                .substring(0, 16);
    }
}
