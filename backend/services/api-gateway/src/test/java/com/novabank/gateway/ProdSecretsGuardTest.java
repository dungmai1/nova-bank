package com.novabank.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import com.novabank.gateway.config.GatewayProperties;

/**
 * With the {@code prod} profile the gateway must refuse to start on the published development
 * token; without it the yml default must keep working. The scan picks up the guard from the
 * startup package, so on the unfixed code the context starts and these assertions fail.
 */
class ProdSecretsGuardTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ServiceStartup.class);

    @Test
    void prod_profile_refuses_the_development_default_token() {
        runner.withPropertyValues("spring.profiles.active=prod")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining("nova.gateway.token"));
    }

    @Test
    void prod_profile_refuses_a_blank_token() {
        runner.withPropertyValues("spring.profiles.active=prod",
                        "nova.gateway.token=")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasMessageContaining("nova.gateway.token"));
    }

    @Test
    void prod_profile_starts_with_an_explicit_token() {
        runner.withPropertyValues("spring.profiles.active=prod",
                        "nova.gateway.token=prod-gateway-token")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void without_the_prod_profile_the_development_default_still_works() {
        runner.withPropertyValues(
                        "nova.gateway.token=dev-gateway-token")
                .run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(GatewayProperties.class).token())
                    .isEqualTo("dev-gateway-token");
        });
    }

    @Configuration
    @EnableConfigurationProperties(GatewayProperties.class)
    @ComponentScan("com.novabank.gateway.startup")
    static class ServiceStartup {
    }
}
