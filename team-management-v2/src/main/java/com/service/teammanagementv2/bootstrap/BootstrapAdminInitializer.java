package com.service.teammanagementv2.bootstrap;

import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.config.BootstrapAdminProperties;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(prefix = "app.bootstrap.admin", name = "enabled", havingValue = "true")
public class BootstrapAdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminInitializer.class);

    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final BootstrapAdminProperties properties;

    public BootstrapAdminInitializer(
            UserAccountRepository userRepository,
            PasswordEncoder passwordEncoder,
            BootstrapAdminProperties properties
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRole(UserRole.SYSTEM_ADMIN)) {
            log.info("Bootstrap admin skipped because a SYSTEM_ADMIN already exists");
            return;
        }

        String username = required(properties.getUsername(), "BOOTSTRAP_ADMIN_USERNAME");
        String password = required(properties.getPassword(), "BOOTSTRAP_ADMIN_PASSWORD");
        if (password.length() < 10) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD must contain at least 10 characters");
        }
        String fullName = required(properties.getFullName(), "BOOTSTRAP_ADMIN_FULL_NAME");
        String email = properties.getEmail() == null || properties.getEmail().isBlank()
                ? null
                : properties.getEmail().trim();

        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new IllegalStateException("Bootstrap username already exists but is not SYSTEM_ADMIN");
        }
        if (email != null && userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalStateException("Bootstrap email already exists but is not SYSTEM_ADMIN");
        }

        UserAccount admin = new UserAccount(
                null,
                username,
                passwordEncoder.encode(password),
                fullName,
                email,
                null,
                UserRole.SYSTEM_ADMIN
        );
        userRepository.save(admin);
        log.info("Bootstrap SYSTEM_ADMIN created for username {}", username);
    }

    private String required(String value, String environmentVariable) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(environmentVariable + " is required when bootstrap admin is enabled");
        }
        return value.trim();
    }
}
