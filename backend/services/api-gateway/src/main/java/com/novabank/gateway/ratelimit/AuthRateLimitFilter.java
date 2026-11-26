package com.novabank.gateway.ratelimit;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.novabank.gateway.config.GatewayProperties;

import reactor.core.publisher.Mono;

/**
 * Edge protection for the public auth routes: brute-force login attempts are capped per client
 * address and window. It runs before routing, so a rejected request never reaches Identity.
 *
 * <p>The bucket is held in memory, which is enough for a single gateway instance. Running more
 * than one replica needs a shared counter (Redis) — otherwise every replica gets its own limit.
 */
@Component
public class AuthRateLimitFilter implements GlobalFilter, Ordered {

    private static final String AUTH_PREFIX = "/api/v1/auth/";
    private static final int MAX_TRACKED_CLIENTS = 10_000;

    private final GatewayProperties properties;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public AuthRateLimitFilter(GatewayProperties properties) {
        this.properties = properties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        GatewayProperties.RateLimit config = properties.rateLimit();
        if (!config.enabled() || !exchange.getRequest().getPath().value().startsWith(AUTH_PREFIX)) {
            return chain.filter(exchange);
        }

        long now = System.nanoTime();
        long windowNanos = config.authWindow().toNanos();
        String key = clientKey(exchange);
        Window window = windows.compute(key, (ignored, current) ->
                current == null || now - current.startNanos >= windowNanos ? new Window(now) : current);
        int used = window.count.incrementAndGet();
        int limit = config.authLimit();

        ServerHttpResponse response = exchange.getResponse();
        response.getHeaders().set("X-RateLimit-Limit", Integer.toString(limit));
        response.getHeaders().set("X-RateLimit-Remaining", Integer.toString(Math.max(0, limit - used)));

        if (used <= limit) {
            pruneIfNeeded(now, windowNanos);
            return chain.filter(exchange);
        }

        long retryAfter = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(window.startNanos + windowNanos - now));
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        response.getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter));
        byte[] body = """
                {"type":"about:blank","title":"Too Many Requests","status":429,\
                "code":"rate_limited","detail":"Too many authentication attempts. Retry in %d seconds.",\
                "retryAfter":%d}""".formatted(retryAfter, retryAfter).getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    private static String clientKey(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        String address = remote == null || remote.getAddress() == null
                ? "unknown"
                : remote.getAddress().getHostAddress();
        return address + "|auth";
    }

    private void pruneIfNeeded(long now, long windowNanos) {
        if (windows.size() <= MAX_TRACKED_CLIENTS) {
            return;
        }
        windows.entrySet().removeIf(entry -> now - entry.getValue().startNanos >= windowNanos);
    }

    @Override
    public int getOrder() {
        return -90;
    }

    private static final class Window {
        private final long startNanos;
        private final AtomicInteger count = new AtomicInteger();

        private Window(long startNanos) {
            this.startNanos = startNanos;
        }
    }
}
