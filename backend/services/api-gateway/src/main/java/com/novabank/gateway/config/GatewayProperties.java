package com.novabank.gateway.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nova.gateway")
public record GatewayProperties(
        String token,
        List<String> corsOrigins,
        RateLimit rateLimit
) {
    public GatewayProperties {
        if (token == null) {
            token = "dev-gateway-token";
        }
        if (corsOrigins == null || corsOrigins.isEmpty()) {
            corsOrigins = List.of("http://localhost:3000", "http://localhost:3001", "http://localhost:3002");
        }
        if (rateLimit == null) {
            rateLimit = new RateLimit(true, 10, Duration.ofMinutes(1));
        }
    }

    /**
     * Per-gateway-instance token bucket for the public authentication routes. A shared Redis
     * limiter would be the next step when the gateway runs more than one replica.
     */
    public record RateLimit(boolean enabled, int authLimit, Duration authWindow) {
        public RateLimit {
            if (authLimit <= 0) {
                authLimit = 10;
            }
            if (authWindow == null || authWindow.isNegative() || authWindow.isZero()) {
                authWindow = Duration.ofMinutes(1);
            }
        }
    }
}
