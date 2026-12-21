package com.service.teammanagementv2.bootstrap;

import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.config.DemoDataProperties;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("local")
@ConditionalOnProperty(prefix = "app.bootstrap.demo", name = "enabled", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final TeamRepository teamRepository;
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final DemoDataProperties properties;

    public DemoDataInitializer(
            TeamRepository teamRepository,
            UserAccountRepository userRepository,
            PasswordEncoder passwordEncoder,
            DemoDataProperties properties
    ) {
        this.teamRepository = teamRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String password = requirePassword();
        String passwordHash = passwordEncoder.encode(password);

        Team team1 = findOrCreateTeam("TEAM-01", "Team 1", "Kinh doanh khu vực trung tâm");
        Team team2 = findOrCreateTeam("TEAM-02", "Team 2", "Kinh doanh khu vực phía Đông");
        Team team3 = findOrCreateTeam("TEAM-03", "Team 3", "Kinh doanh khu vực phía Tây");

        createUserIfMissing(null, "admin.demo", passwordHash, "Lê Hoàng Nam", "admin.demo@example.test", UserRole.ADMIN);
        createUserIfMissing(team1, "leader.team1", passwordHash, "Trần Minh", "leader.team1@example.test", UserRole.LEADER);
        createUserIfMissing(team2, "leader.team2", passwordHash, "Lê Thảo", "leader.team2@example.test", UserRole.LEADER);
        createUserIfMissing(team3, "leader.team3", passwordHash, "Nguyễn Duy", "leader.team3@example.test", UserRole.LEADER);
        createUserIfMissing(team1, "member.team1", passwordHash, "Phạm Lan", "member.team1@example.test", UserRole.USER);
        createUserIfMissing(team2, "member.team2", passwordHash, "Nguyễn Duy Anh", "member.team2@example.test", UserRole.USER);
        createUserIfMissing(team3, "member.team3", passwordHash, "Lê Thành", "member.team3@example.test", UserRole.USER);

        log.info("Local demo data is ready: 3 teams and 7 test accounts");
    }

    private Team findOrCreateTeam(String code, String name, String description) {
        return teamRepository.findByCodeIgnoreCase(code)
                .orElseGet(() -> teamRepository.save(new Team(code, name, description)));
    }

    private void createUserIfMissing(
            Team team,
            String username,
            String passwordHash,
            String fullName,
            String email,
            UserRole role
    ) {
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            return;
        }
        userRepository.save(new UserAccount(team, username, passwordHash, fullName, email, null, role));
    }

    private String requirePassword() {
        String password = properties.getPassword();
        if (password == null || password.length() < 10) {
            throw new IllegalStateException("BOOTSTRAP_DEMO_PASSWORD must contain at least 10 characters");
        }
        return password;
    }
}
