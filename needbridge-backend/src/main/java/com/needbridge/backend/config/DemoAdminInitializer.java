package com.needbridge.backend.config;

import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Creates the built-in administrator account for local demos.
 *
 * The account is created only when SEED_DEMO_ADMIN is true and both
 * DEMO_ADMIN_USERNAME and DEMO_ADMIN_PASSWORD are set. No credential is
 * hardcoded in the source, and nothing is created in production unless the
 * operator opts in. Existing accounts are never modified.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DemoAdminInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${SEED_DEMO_ADMIN:false}")
    private boolean seedEnabled;

    @Value("${DEMO_ADMIN_USERNAME:}")
    private String adminUsername;

    @Value("${DEMO_ADMIN_PASSWORD:}")
    private String adminPassword;

    @Override
    public void run(String... args) {
        if (!seedEnabled) {
            return;
        }
        if (adminUsername == null || adminUsername.isBlank()
                || adminPassword == null || adminPassword.isBlank()) {
            log.warn("SEED_DEMO_ADMIN is true but the demo admin credentials are empty. Skipping.");
            return;
        }
        if (userRepository.existsByUsername(adminUsername)) {
            log.info("Demo admin account '{}' already exists. Leaving it unchanged.", adminUsername);
            return;
        }

        User admin = User.builder()
                .username(adminUsername)
                .password(passwordEncoder.encode(adminPassword))
                .email(adminUsername + "@needbridge.local")
                .roles(List.of(Role.ADMIN))
                .verified(true)
                .verificationStatus("VERIFIED")
                .build();

        userRepository.save(admin);
        log.info("Demo admin account '{}' created.", adminUsername);
    }
}
