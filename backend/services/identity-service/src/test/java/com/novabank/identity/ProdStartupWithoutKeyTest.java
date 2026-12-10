package com.novabank.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Base64;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.novabank.identity.security.JwtService;

/**
 * A production start without {@code JWT_PRIVATE_KEY} must fail before it writes anything: today it
 * generates a key into {@code signing_keys} first and only then refuses to start, so a later
 * development start on the same database signs with a key nobody meant to keep. With the prod
 * profile the fallback is off, and the refusal must leave the table empty; dev keeps generating.
 *
 * <p>Docker must be reachable; without it the class is skipped, like the other identity DB tests.
 */
@Testcontainers(disabledWithoutDocker = true)
class ProdStartupWithoutKeyTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("identity_db")
            .withUsername("novabank")
            .withPassword("prod-db-password");

    @BeforeAll
    static void migrateOnce() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @BeforeEach
    void clearStoredKeys() throws Exception {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("delete from signing_keys");
        }
    }

    @Test
    void a_prod_start_without_a_configured_key_fails_and_stores_no_key() throws Exception {
        Throwable failure = catchThrowable(() -> start().close());

        // read after the refused start: it must not have written the key it would not use
        assertThat(storedKeys()).as("signing_keys rows after a refused prod start").isZero();
        // and the refusal comes from the signing-key load, not from the startup guard after it
        assertThat(failure).hasStackTraceContaining("generate-if-missing");
    }

    @Test
    void a_prod_start_with_a_configured_key_starts_and_stores_no_key() throws Exception {
        String pem = pem();

        try (ConfigurableApplicationContext context = start("nova.identity.jwt.private-key=" + pem)) {
            assertThat(context.getBean(JwtService.class).publicKey()).isNotNull();
        }

        assertThat(storedKeys()).isZero();
    }

    /** Dev and test keep the original behaviour: no configured key means one generated and stored. */
    @Test
    void without_the_prod_profile_a_start_still_generates_and_stores_the_key() throws Exception {
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(IdentityServiceApplication.class)
                .run(args("nova.identity.internal-token=dev-internal-token",
                        "nova.identity.demo-seed=false"))) {
            assertThat(context.getBean(JwtService.class).publicKey()).isNotNull();
        }

        assertThat(storedKeys()).isEqualTo(1);
    }

    private ConfigurableApplicationContext start(String... extra) {
        return new SpringApplicationBuilder(IdentityServiceApplication.class)
                .profiles("prod")
                .run(args(concat(new String[] {"nova.identity.internal-token=prod-internal-token",
                        "nova.identity.demo-seed=false"}, extra)));
    }

    /** Command line arguments: they outrank application.yml, which the app loads as usual. */
    private static String[] args(String... extra) {
        String[] base = {
                "--server.port=0",
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword()};
        String[] all = new String[base.length + extra.length];
        System.arraycopy(base, 0, all, 0, base.length);
        for (int i = 0; i < extra.length; i++) {
            all[base.length + i] = "--" + extra[i];
        }
        return all;
    }

    private static String[] concat(String[] first, String[] second) {
        String[] all = new String[first.length + second.length];
        System.arraycopy(first, 0, all, 0, first.length);
        System.arraycopy(second, 0, all, first.length, second.length);
        return all;
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword());
    }

    private static int storedKeys() throws SQLException {
        try (Connection connection = connect();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("select count(*) from signing_keys")) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static String pem() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        return "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(pair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
    }
}
