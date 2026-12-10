package com.novabank.notification;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import com.novabank.notification.config.NotificationProperties;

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
                        .hasMessageContaining("nova.notification.gateway-token")
                        .hasMessageContaining("spring.datasource.password"));
    }

    @Test
    void prod_profile_refuses_a_blank_token() {
        runner.withPropertyValues("spring.profiles.active=prod",
                        "nova.notification.gateway-token=",
                        "spring.datasource.password=prod-db-password")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining("nova.notification.gateway-token"));
    }

    @Test
    void prod_profile_starts_with_explicit_secrets() {
        runner.withPropertyValues("spring.profiles.active=prod",
                        "nova.notification.gateway-token=prod-gateway-token",
                        "spring.datasource.password=prod-db-password")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void without_the_prod_profile_the_development_defaults_still_work() {
        runner.withPropertyValues(
                        "nova.notification.gateway-token=dev-gateway-token")
                .run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(NotificationProperties.class).gatewayToken())
                    .isEqualTo("dev-gateway-token");
        });
    }

    @Configuration
    @EnableConfigurationProperties(NotificationProperties.class)
    @ComponentScan("com.novabank.notification.startup")
    static class ServiceStartup {
    }
}
