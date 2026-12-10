package com.novabank.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.boot.test.web.server.LocalManagementPort;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

/**
 * Drives the real gateway filter chain (Spring Security + routes + identity header filter) against
 * a stub upstream that echoes the headers it received. Only the JWKS fetch is replaced: the
 * decoder verifies against a locally generated key instead of Identity's JWKS endpoint.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "nova.gateway.token=gw-test-token",
                "nova.gateway.rate-limit.enabled=false",
                "management.endpoints.web.exposure.include=health,prometheus",
                "IDENTITY_URI=http://localhost:${gateway.test.upstream-port}",
                "WALLET_URI=http://localhost:${gateway.test.upstream-port}",
                "NOTIFICATION_URI=http://localhost:${gateway.test.upstream-port}"
        })
class GatewaySecurityTest {

    private static final KeyPair KEYS = generateKeys();
    private static final Map<String, List<String>> LAST_UPSTREAM_HEADERS = new ConcurrentHashMap<>();
    private static HttpServer upstream;

    @BeforeAll
    static void startUpstream() throws Exception {
        upstream = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        upstream.createContext("/", exchange -> {
            LAST_UPSTREAM_HEADERS.clear();
            exchange.getRequestHeaders().forEach((name, values) ->
                    LAST_UPSTREAM_HEADERS.put(name.toLowerCase(), List.copyOf(values)));
            byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        upstream.start();
        System.setProperty("gateway.test.upstream-port", String.valueOf(upstream.getAddress().getPort()));
    }

    @AfterAll
    static void stopUpstream() {
        upstream.stop(0);
        System.clearProperty("gateway.test.upstream-port");
    }

    @TestConfiguration
    static class LocalJwtDecoder {
        @Bean
        @Primary
        ReactiveJwtDecoder reactiveJwtDecoder() {
            return NimbusReactiveJwtDecoder.withPublicKey((RSAPublicKey) KEYS.getPublic()).build();
        }
    }

    @Value("${local.server.port}")
    int port;

    @LocalManagementPort
    int managementPort;

    WebTestClient client;

    @BeforeEach
    void client() {
        LAST_UPSTREAM_HEADERS.clear();
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void protected_routes_need_a_valid_bearer_token() {
        client.get().uri("/api/v1/wallets").exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.code").isEqualTo("unauthorized");
        client.get().uri("/api/v1/wallets").header("Authorization", "Bearer not.a.jwt").exchange()
                .expectStatus().isUnauthorized();
        assertThat(LAST_UPSTREAM_HEADERS).as("request must not reach the upstream").isEmpty();
    }

    @Test
    void a_token_signed_by_another_key_is_rejected() throws Exception {
        String forged = token(generateKeys(), "attacker");

        client.get().uri("/api/v1/wallets").header("Authorization", "Bearer " + forged).exchange()
                .expectStatus().isUnauthorized();
        assertThat(LAST_UPSTREAM_HEADERS).isEmpty();
    }

    @Test
    void internal_and_jwks_paths_are_not_reachable_through_the_gateway_even_with_a_valid_token() throws Exception {
        String valid = token(KEYS, "11111111-1111-4111-8111-000000000001");

        client.get().uri("/internal/v1/users/by-phone/0901000001")
                .header("Authorization", "Bearer " + valid).exchange().expectStatus().isForbidden();
        client.post().uri("/internal/v1/wallets/x/credit")
                .header("Authorization", "Bearer " + valid).exchange().expectStatus().isForbidden();
        client.get().uri("/.well-known/jwks.json")
                .header("Authorization", "Bearer " + valid).exchange().expectStatus().isForbidden();
        assertThat(LAST_UPSTREAM_HEADERS).isEmpty();
    }

    @Test
    void client_supplied_identity_headers_are_replaced_with_the_verified_identity() throws Exception {
        String userId = "11111111-1111-4111-8111-000000000001";

        client.get().uri("/api/v1/wallets")
                .header("Authorization", "Bearer " + token(KEYS, userId))
                .header("X-User-Id", "99999999-9999-4999-8999-999999999999")
                .header("X-User-Tier", "PLATINUM")
                .header("X-Gateway-Token", "forged")
                .header("X-Internal-Token", "forged")
                .exchange().expectStatus().isOk();

        assertThat(LAST_UPSTREAM_HEADERS.get("x-user-id")).containsExactly(userId);
        assertThat(LAST_UPSTREAM_HEADERS.get("x-user-tier")).containsExactly("GOLD");
        assertThat(LAST_UPSTREAM_HEADERS.get("x-gateway-token")).containsExactly("gw-test-token");
        assertThat(LAST_UPSTREAM_HEADERS).doesNotContainKey("x-internal-token");
    }

    @Test
    void public_auth_route_forwards_no_identity_even_if_the_client_sends_some() {
        client.post().uri("/api/v1/auth/login")
                .header("X-User-Id", "99999999-9999-4999-8999-999999999999")
                .header("X-Gateway-Token", "forged")
                .header("X-Internal-Token", "forged")
                .exchange().expectStatus().isOk();

        assertThat(LAST_UPSTREAM_HEADERS).doesNotContainKeys("x-user-id", "x-gateway-token", "x-internal-token");
        assertThat(LAST_UPSTREAM_HEADERS).containsKey("x-request-id");
    }

    @Test
    void echoes_the_correlation_id_it_forwarded_to_the_client() throws Exception {
        String userId = "11111111-1111-4111-8111-000000000001";

        client.get().uri("/api/v1/wallets")
                .header("Authorization", "Bearer " + token(KEYS, userId))
                .header("X-Request-Id", "abc")
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Request-Id", "abc");

        assertThat(LAST_UPSTREAM_HEADERS.get("x-request-id")).containsExactly("abc");
    }

    @Test
    void generates_the_correlation_id_when_the_client_sends_none_and_returns_the_one_it_forwarded() throws Exception {
        String userId = "11111111-1111-4111-8111-000000000001";

        String echoed = client.get().uri("/api/v1/wallets")
                .header("Authorization", "Bearer " + token(KEYS, userId))
                .exchange().expectStatus().isOk()
                .returnResult(String.class).getResponseHeaders().getFirst("X-Request-Id");

        assertThat(echoed).isNotBlank();
        assertThat(LAST_UPSTREAM_HEADERS.get("x-request-id")).containsExactly(echoed);
    }

    @Test
    void prometheus_is_served_on_the_management_port_only() throws Exception {
        client.get().uri("/actuator/prometheus").exchange()
                .expectStatus().isNotFound();
        client.get().uri("/actuator/prometheus")
                .header("Authorization", "Bearer " + token(KEYS, "11111111-1111-4111-8111-000000000001"))
                .exchange()
                .expectStatus().isNotFound();

        WebTestClient.bindToServer().baseUrl("http://localhost:" + managementPort).build()
                .get().uri("/actuator/prometheus").exchange()
                .expectStatus().isOk();
    }

    private static String token(KeyPair keys, String subject) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(subject)
                .issuer("novabank-identity")
                .issueTime(Date.from(Instant.now()))
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .claim("phone", "0901000001")
                .claim("name", "Nam")
                .claim("tier", "GOLD")
                .claim("roles", List.of("USER"))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        jwt.sign(new RSASSASigner((RSAPrivateKey) keys.getPrivate()));
        return jwt.serialize();
    }

    private static KeyPair generateKeys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
