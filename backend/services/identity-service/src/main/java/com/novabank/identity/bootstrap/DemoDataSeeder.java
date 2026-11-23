package com.novabank.identity.bootstrap;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.novabank.identity.config.IdentityProperties;
import com.novabank.identity.domain.KycStatus;
import com.novabank.identity.domain.Tier;
import com.novabank.identity.domain.User;
import com.novabank.identity.domain.UserStatus;
import com.novabank.identity.repository.UserRepository;

/**
 * Fixed demo identities so Wallet Core's demo data can reference stable user ids.
 * Password for all demo users: Nova@123456
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    public static final UUID NAM_ID = UUID.fromString("11111111-1111-4111-8111-000000000001");
    public static final UUID HUNG_ID = UUID.fromString("11111111-1111-4111-8111-000000000002");
    public static final UUID ANH_ID = UUID.fromString("11111111-1111-4111-8111-000000000003");
    public static final String DEMO_PASSWORD = "Nova@123456";

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final IdentityProperties properties;

    public DemoDataSeeder(UserRepository users, PasswordEncoder passwordEncoder, IdentityProperties properties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.demoSeed() || users.count() > 0) {
            return;
        }
        Instant now = Instant.now();
        String hash = passwordEncoder.encode(DEMO_PASSWORD);
        users.save(new User(NAM_ID, "0901000001", "nam@novabank.vn", "Nguyễn Văn Nam",
                hash, UserStatus.ACTIVE, Tier.GOLD, KycStatus.VERIFIED, now));
        users.save(new User(HUNG_ID, "0901000002", "hung@novabank.vn", "Trần Hùng",
                hash, UserStatus.ACTIVE, Tier.STANDARD, KycStatus.VERIFIED, now));
        users.save(new User(ANH_ID, "0901000003", "anh@novabank.vn", "Lê Minh Anh",
                hash, UserStatus.ACTIVE, Tier.PLATINUM, KycStatus.VERIFIED, now));
        log.info("Seeded {} demo identities (password: {})", 3, DEMO_PASSWORD);
    }
}
