package com.novabank.identity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import com.novabank.identity.config.IdentityProperties;

/**
 * With the {@code prod} profile the service must refuse to start on the published development
 * secrets; without it the yml defaults must keep working. The scan picks up the guard from the
 * startup package, so on the unfixed code the context starts and these assertions fail.
 */
class ProdSecretsGuardTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ServiceStartup.class);

    @Test
    void prod_profile_refuses_the_development_defaults() {
        runner.withPropertyValues("spring.profiles.active=prod",
                        "spring.datasource.password=novabank")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure()
                        .hasMessageContaining("nova.identity.internal-token")
                        .hasMessageContaining("spring.datasource.password"));
    }

    @Test
    void prod_profile_refuses_a_blank_token() {
        runner.withPropertyValues("spring.profiles.active=prod",
                        "nova.identity.internal-token=",
                        "spring.datasource.password=prod-db-password")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining("nova.identity.internal-token"));
    }

    @Test
    void prod_profile_refuses_to_keep_the_signing_key_in_the_database() {
        runner.withPropertyValues("spring.profiles.active=prod",
                        "nova.identity.internal-token=prod-internal-token",
                        "spring.datasource.password=prod-db-password")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining("JWT_PRIVATE_KEY"));
    }

    @Test
    void prod_profile_starts_with_explicit_secrets() {
        runner.withPropertyValues("spring.profiles.active=prod",
                        "nova.identity.internal-token=prod-internal-token",
                        "spring.datasource.password=prod-db-password",
                        // the guard only checks that a key is configured, not that it parses
                        "nova.identity.jwt.private-key=-----BEGIN PRIVATE KEY----- prod-key -----END PRIVATE KEY-----")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void without_the_prod_profile_the_development_defaults_still_work() {
        runner.withPropertyValues(
                        "nova.identity.internal-token=dev-internal-token")
                .run(context -> {
            assertThat(context).hasNotFailed();
            IdentityProperties properties = context.getBean(IdentityProperties.class);
            assertThat(properties.internalToken()).isEqualTo("dev-internal-token");
        });
    }

    @Configuration
    @EnableConfigurationProperties(IdentityProperties.class)
    @ComponentScan("com.novabank.identity.startup")
    static class ServiceStartup {
    }
}
