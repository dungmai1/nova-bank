package com.novabank.identity.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties(prefix = "nova.identity")
public record IdentityProperties(
        Jwt jwt,
        Refresh refresh,
        Sessions sessions,
        String internalToken,
        boolean demoSeed,
        String issuer
) {
    public IdentityProperties {
        if (jwt == null) {
            jwt = new Jwt(Duration.ofMinutes(15), Duration.ofDays(30), null);
        }
        if (refresh == null) {
            refresh = new Refresh(Duration.ofSeconds(30));
        }
        if (sessions == null) {
            sessions = new Sessions(10);
        }
    }

    public record Jwt(Duration accessTtl, Duration refreshTtl, String privateKey,
            Boolean generateIfMissing) {
        /** Code that has no opinion on the fallback: unset means the fallback is on. */
        public Jwt(Duration accessTtl, Duration refreshTtl, String privateKey) {
            this(accessTtl, refreshTtl, privateKey, null);
        }

        @ConstructorBinding
        public Jwt {
            if (accessTtl == null) {
                accessTtl = Duration.ofMinutes(15);
            }
            if (refreshTtl == null) {
                refreshTtl = Duration.ofDays(30);
            }
            if (generateIfMissing == null) {
                generateIfMissing = Boolean.TRUE;
            }
        }
    }

    /**
     * How long after a rotation the rotated token is still accepted as "the same client asked
     * twice" (two tabs) instead of reuse. Zero or negative turns the grace window off.
     */
    public record Refresh(Duration reuseGrace) {
        public Refresh {
            if (reuseGrace == null) {
                reuseGrace = Duration.ofSeconds(30);
            }
        }
    }

    /**
     * How many refresh sessions (devices) one user may hold at once. Logging in or issuing a sibling
     * beyond that revokes the oldest. Zero or negative turns the cap off.
     */
    public record Sessions(int maxPerUser) {
    }
}
