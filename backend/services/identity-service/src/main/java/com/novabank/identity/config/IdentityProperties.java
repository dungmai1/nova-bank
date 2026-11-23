package com.novabank.identity.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nova.identity")
public record IdentityProperties(
        Jwt jwt,
        String internalToken,
        boolean demoSeed,
        String issuer
) {
    public IdentityProperties {
        if (jwt == null) {
            jwt = new Jwt(Duration.ofMinutes(15), Duration.ofDays(30));
        }
    }

    public record Jwt(Duration accessTtl, Duration refreshTtl) {
        public Jwt {
            if (accessTtl == null) {
                accessTtl = Duration.ofMinutes(15);
            }
            if (refreshTtl == null) {
                refreshTtl = Duration.ofDays(30);
            }
        }
    }
}
