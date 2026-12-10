package com.novabank.identity.startup;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.novabank.identity.config.IdentityProperties;

/**
 * A deployment started with the {@code prod} profile must not run on the public development
 * defaults, and must not keep the token signing key in the database. Dev and test do not activate
 * the profile, so their yml defaults still apply.
 */
@Component
@Profile("prod")
public class ProdSecretsGuard implements InitializingBean {

    private static final List<String> DEV_TOKENS = List.of("dev-internal-token", "dev-gateway-token");
    private static final String DEV_DB_PASSWORD = "novabank";

    private final IdentityProperties properties;
    private final String dbPassword;

    public ProdSecretsGuard(IdentityProperties properties,
            @Value("${spring.datasource.password:}") String dbPassword) {
        this.properties = properties;
        this.dbPassword = dbPassword;
    }

    @Override
    public void afterPropertiesSet() {
        List<String> offenders = new ArrayList<>();
        requireToken(offenders, "nova.identity.internal-token (INTERNAL_TOKEN)", properties.internalToken());
        requirePassword(offenders, "spring.datasource.password (DB_PASSWORD)", dbPassword);
        requireSigningKey(offenders, properties);
        if (!offenders.isEmpty()) {
            throw new IllegalStateException("Refusing to start with the prod profile: "
                    + "replace the development defaults with real values for " + offenders);
        }
    }

    private static void requireToken(List<String> offenders, String name, String value) {
        if (value == null || value.isBlank() || DEV_TOKENS.contains(value)) {
            offenders.add(name);
        }
    }

    private static void requirePassword(List<String> offenders, String name, String value) {
        if (value == null || value.isBlank() || DEV_DB_PASSWORD.equals(value)) {
            offenders.add(name);
        }
    }

    /** Production signs with the configured key; without one the key would be generated into the DB. */
    private static void requireSigningKey(List<String> offenders, IdentityProperties properties) {
        String privateKey = properties.jwt().privateKey();
        if (privateKey == null || privateKey.isBlank()) {
            offenders.add("nova.identity.jwt.private-key (JWT_PRIVATE_KEY)");
        }
    }
}
