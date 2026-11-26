package com.novabank.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import com.novabank.gateway.config.GatewayProperties;

import reactor.core.publisher.Mono;

class AuthRateLimitFilterTest {

    private static final InetSocketAddress CLIENT = new InetSocketAddress("127.0.0.1", 43210);

    private final GatewayProperties properties = new GatewayProperties(
            "test-token",
            List.of("http://localhost:3002"),
            new GatewayProperties.RateLimit(true, 2, Duration.ofMinutes(1)));
    private final AuthRateLimitFilter filter = new AuthRateLimitFilter(properties);
    private final AtomicInteger reached = new AtomicInteger();
    private final GatewayFilterChain chain = exchange -> {
        reached.incrementAndGet();
        return Mono.empty();
    };

    @Test
    void allows_requests_up_to_the_limit_and_rejects_the_next_one() {
        assertThat(call("/api/v1/auth/login").getResponse().getStatusCode())
                .isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(call("/api/v1/auth/login").getResponse().getStatusCode())
                .isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS);

        MockServerWebExchange blocked = call("/api/v1/auth/login");

        assertThat(blocked.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(blocked.getResponse().getHeaders().getFirst("Retry-After")).isNotBlank();
        assertThat(blocked.getResponse().getHeaders().getFirst("X-RateLimit-Limit")).isEqualTo("2");
        assertThat(blocked.getResponse().getBodyAsString().block())
                .contains("\"code\":\"rate_limited\"");

        // The rejected request never reaches the routing layer.
        assertThat(reached).hasValue(2);
    }

    @Test
    void does_not_limit_non_auth_routes() {
        for (int i = 0; i < 10; i++) {
            assertThat(call("/api/v1/wallets").getResponse().getStatusCode())
                    .isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        }
        assertThat(reached).hasValue(10);
    }

    @Test
    void can_be_disabled() {
        GatewayProperties disabled = new GatewayProperties(
                "test-token",
                List.of("http://localhost:3002"),
                new GatewayProperties.RateLimit(false, 1, Duration.ofMinutes(1)));
        AuthRateLimitFilter off = new AuthRateLimitFilter(disabled);

        for (int i = 0; i < 5; i++) {
            MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.post("/api/v1/auth/login").remoteAddress(CLIENT).build());
            off.filter(exchange, chain).block();
            assertThat(exchange.getResponse().getStatusCode()).isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        }
    }

    private MockServerWebExchange call(String path) {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post(path).remoteAddress(CLIENT).build());
        filter.filter(exchange, chain).block();
        return exchange;
    }
}
