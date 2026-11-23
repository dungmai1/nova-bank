package com.novabank.gateway.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nova.gateway")
public record GatewayProperties(
        String token,
        List<String> corsOrigins
) {
    public GatewayProperties {
        if (token == null) {
            token = "dev-gateway-token";
        }
        if (corsOrigins == null || corsOrigins.isEmpty()) {
            corsOrigins = List.of("http://localhost:3000", "http://localhost:3001", "http://localhost:3002");
        }
    }
}
