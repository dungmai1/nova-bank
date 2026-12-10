package com.novabank.notification.startup;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.novabank.notification.config.NotificationProperties;

/**
 * A deployment started with the {@code prod} profile must not run on the public development
 * defaults. Dev and test do not activate the profile, so their yml defaults still apply.
 */
@Component
@Profile("prod")
public class ProdSecretsGuard implements InitializingBean {

    private static final List<String> DEV_TOKENS = List.of("dev-internal-token", "dev-gateway-token");
    private static final String DEV_DB_PASSWORD = "novabank";

    private final NotificationProperties properties;
    private final String dbPassword;

    public ProdSecretsGuard(NotificationProperties properties,
            @Value("${spring.datasource.password:}") String dbPassword) {
        this.properties = properties;
        this.dbPassword = dbPassword;
    }

    @Override
    public void afterPropertiesSet() {
        List<String> offenders = new ArrayList<>();
        requireToken(offenders, "nova.notification.gateway-token (GATEWAY_TOKEN)", properties.gatewayToken());
        requirePassword(offenders, "spring.datasource.password (DB_PASSWORD)", dbPassword);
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
}
