package com.novabank.fraud.startup;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.novabank.fraud.config.FraudProperties;

/**
 * A deployment started with the {@code prod} profile must not run on the public development
 * defaults. Dev and test do not activate the profile, so their yml defaults still apply.
 */
@Component
@Profile("prod")
public class ProdSecretsGuard implements InitializingBean {

    private static final List<String> DEV_TOKENS = List.of("dev-internal-token", "dev-gateway-token");

    private final FraudProperties properties;

    public ProdSecretsGuard(FraudProperties properties) {
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        List<String> offenders = new ArrayList<>();
        requireToken(offenders, "nova.fraud.internal-token (INTERNAL_TOKEN)", properties.internalToken());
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
}
