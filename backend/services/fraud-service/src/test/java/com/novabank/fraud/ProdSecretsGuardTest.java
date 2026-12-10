package com.novabank.fraud;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import com.novabank.fraud.config.FraudProperties;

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
        runner.withPropertyValues("spring.profiles.active=prod")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining("nova.fraud.internal-token"));
    }

    @Test
    void prod_profile_refuses_a_blank_token() {
        runner.withPropertyValues("spring.profiles.active=prod",
                        "nova.fraud.internal-token=")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining("nova.fraud.internal-token"));
    }

    @Test
    void prod_profile_starts_with_explicit_secrets() {
        runner.withPropertyValues("spring.profiles.active=prod",
                        "nova.fraud.internal-token=prod-internal-token")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void without_the_prod_profile_the_development_defaults_still_work() {
        runner.withPropertyValues(
                        "nova.fraud.internal-token=dev-internal-token")
                .run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(FraudProperties.class).internalToken())
                    .isEqualTo("dev-internal-token");
        });
    }

    @Configuration
    @EnableConfigurationProperties(FraudProperties.class)
    @ComponentScan("com.novabank.fraud.startup")
    static class ServiceStartup {
    }
}
