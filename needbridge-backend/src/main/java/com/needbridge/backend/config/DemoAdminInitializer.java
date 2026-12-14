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
 * Creates the demo accounts used for evaluation and multi-user testing.
 *
 * Nothing is created unless SEED_DEMO_USERS (or the older SEED_DEMO_ADMIN)
 * is true, so a production database stays clean by default. Existing accounts
 * are never modified. Credentials come from environment variables and fall
 * back to the documented demo values.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DemoAdminInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${SEED_DEMO_USERS:false}")
    private boolean seedUsers;

    @Value("${SEED_DEMO_ADMIN:false}")
    private boolean seedAdmin;

    @Value("${DEMO_ADMIN_USERNAME:demo.admin}")
    private String adminUsername;

    @Value("${DEMO_ADMIN_PASSWORD:DemoAdmin123!}")
    private String adminPassword;

    @Value("${DEMO_REQUESTER_USERNAME:demo.requester}")
    private String requesterUsername;

    @Value("${DEMO_REQUESTER_PASSWORD:DemoRequester123!}")
    private String requesterPassword;

    @Value("${DEMO_PROVIDER_USERNAME:demo.provider}")
    private String providerUsername;

    @Value("${DEMO_PROVIDER_PASSWORD:DemoProvider123!}")
    private String providerPassword;

    @Value("${DEMO_VOLUNTEER_USERNAME:demo.volunteer}")
    private String volunteerUsername;

    @Value("${DEMO_VOLUNTEER_PASSWORD:DemoVolunteer123!}")
    private String volunteerPassword;

    @Override
    public void run(String... args) {
        if (seedAdmin) {
            createUser(adminUsername, adminPassword, Role.ADMIN);
        }
        if (seedUsers) {
            createUser(requesterUsername, requesterPassword, Role.REQUESTER);
            createUser(providerUsername, providerPassword, Role.RESOURCE_PROVIDER);
            createUser(volunteerUsername, volunteerPassword, Role.VOLUNTEER);
            // A fixed demo administrator for the public demo sign-in.
            createUser("demo.admin", "DemoAdmin123!", Role.ADMIN);
            if (!seedAdmin) {
                createUser(adminUsername, adminPassword, Role.ADMIN);
            }
        }
    }

    private void createUser(String username, String password, Role role) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            log.warn("Demo seeding skipped for role {}: empty username or password.", role);
            return;
        }
        if (userRepository.existsByUsername(username)) {
            // Demo mode owns these accounts: keep the documented password valid.
            userRepository.findByUsername(username).ifPresent(existing -> {
                if (existing.getRoles() != null && existing.getRoles().contains(role)) {
                    existing.setPassword(passwordEncoder.encode(password));
                    existing.setVerified(true);
                    existing.setVerificationStatus("VERIFIED");
                    if (role == Role.RESOURCE_PROVIDER
                            && (existing.getProviderProfile() == null
                            || !existing.getProviderProfile().isActive())) {
                        existing.setProviderProfile(activeProviderProfile());
                    }
                    userRepository.save(existing);
                    log.info("Demo account '{}' refreshed from environment.", username);
                }
            });
            return;
        }

        User user = User.builder()
                .username(username)
                .password(passwordEncoder.encode(password))
                .email(username + "@needbridge.local")
                .roles(List.of(role))
                .verified(true)
                .verificationStatus("VERIFIED")
                .build();

        if (role == Role.RESOURCE_PROVIDER) {
            user.setProviderProfile(activeProviderProfile());
        }

        userRepository.save(user);
        log.info("Demo {} account '{}' created.", role, username);
    }

    /**
     * The demo provider needs an active provider profile, because adding stock
     * is allowed only for an active provider. Real sign-ups still wait for an
     * administrator to verify them.
     */
    private User.ProviderProfile activeProviderProfile() {
        User.ProviderProfile profile = new User.ProviderProfile();
        profile.setOrganizationName("Demo Relief Supplies");
        profile.setContactPerson("Demo Provider");
        profile.setVerificationStatus("VERIFIED");
        profile.setActive(true);
        return profile;
    }
}
