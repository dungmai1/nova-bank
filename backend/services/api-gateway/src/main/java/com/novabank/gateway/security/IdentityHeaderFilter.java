package com.novabank.gateway.security;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.novabank.gateway.config.GatewayProperties;

import reactor.core.publisher.Mono;

/**
 * Single place where identity enters the backend. The gateway strips any client-supplied
 * identity/internal headers (spoofing defence), verifies the JWT, and forwards derived,
 * URL-encoded identity headers plus a shared gateway token.
 */
@Component
public class IdentityHeaderFilter implements GlobalFilter, Ordered {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_PHONE = "X-User-Phone";
    public static final String USER_NAME = "X-User-Name";
    public static final String USER_TIER = "X-User-Tier";
    public static final String GATEWAY_TOKEN = "X-Gateway-Token";
    public static final String INTERNAL_TOKEN = "X-Internal-Token";
    public static final String REQUEST_ID = "X-Request-Id";

    private final GatewayProperties properties;

    public IdentityHeaderFilter(GatewayProperties properties) {
        this.properties = properties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest.Builder builder = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(USER_ID);
                    headers.remove(USER_PHONE);
                    headers.remove(USER_NAME);
                    headers.remove(USER_TIER);
                    headers.remove(GATEWAY_TOKEN);
                    headers.remove(INTERNAL_TOKEN);
                });
        String requestId = exchange.getRequest().getHeaders().getFirst(REQUEST_ID);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
            builder.header(REQUEST_ID, requestId);
        }
        // Echo the id the backend was given, so a user can quote it when reporting a failure.
        exchange.getResponse().getHeaders().set(REQUEST_ID, requestId);

        return exchange.getPrincipal()
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(authentication -> {
                    var jwt = authentication.getToken();
                    builder.header(USER_ID, jwt.getSubject());
                    builder.header(USER_PHONE, encode(jwt.getClaimAsString("phone")));
                    builder.header(USER_NAME, encode(jwt.getClaimAsString("name")));
                    builder.header(USER_TIER, encode(jwt.getClaimAsString("tier")));
                    builder.header(GATEWAY_TOKEN, properties.token());
                    return builder.build();
                })
                .defaultIfEmpty(builder.build())
                .flatMap(request -> chain.filter(exchange.mutate().request(request).build()));
    }

    private static String encode(String value) {
        return value == null ? "" : URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @Override
    public int getOrder() {
        // After the security web filter has populated the principal.
        return -100;
    }
}
