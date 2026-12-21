package com.service.teammanagementv2.bootstrap;

import com.service.teammanagementv2.config.DemoDataProperties;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoDataInitializerTest {

    @Test
    void createsSevenAccountsWhenDemoUsersDoNotExist() throws Exception {
        TeamRepository teamRepository = mock(TeamRepository.class);
        UserAccountRepository userRepository = mock(UserAccountRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        DemoDataProperties properties = properties();

        when(teamRepository.findByCodeIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(teamRepository.save(any(Team.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.existsByUsernameIgnoreCase(anyString())).thenReturn(false);
        when(passwordEncoder.encode("Demo@12345")).thenReturn("bcrypt-hash");

        DemoDataInitializer initializer = new DemoDataInitializer(
                teamRepository,
                userRepository,
                passwordEncoder,
                properties
        );
        initializer.run(new DefaultApplicationArguments(new String[0]));

        verify(teamRepository, times(3)).save(any(Team.class));
        verify(userRepository, times(7)).save(any(UserAccount.class));
        verify(passwordEncoder).encode("Demo@12345");
    }

    @Test
    void isIdempotentForExistingTeamsAndUsers() throws Exception {
        TeamRepository teamRepository = mock(TeamRepository.class);
        UserAccountRepository userRepository = mock(UserAccountRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

        when(teamRepository.findByCodeIgnoreCase("TEAM-01"))
                .thenReturn(Optional.of(new Team("TEAM-01", "Team 1", "Team 1")));
        when(teamRepository.findByCodeIgnoreCase("TEAM-02"))
                .thenReturn(Optional.of(new Team("TEAM-02", "Team 2", "Team 2")));
        when(teamRepository.findByCodeIgnoreCase("TEAM-03"))
                .thenReturn(Optional.of(new Team("TEAM-03", "Team 3", "Team 3")));
        when(userRepository.existsByUsernameIgnoreCase(anyString())).thenReturn(true);
        when(passwordEncoder.encode("Demo@12345")).thenReturn("bcrypt-hash");

        DemoDataInitializer initializer = new DemoDataInitializer(
                teamRepository,
                userRepository,
                passwordEncoder,
                properties()
        );
        initializer.run(new DefaultApplicationArguments(new String[0]));

        verify(teamRepository, times(0)).save(any(Team.class));
        verify(userRepository, times(0)).save(any(UserAccount.class));
    }

    private DemoDataProperties properties() {
        DemoDataProperties properties = new DemoDataProperties();
        properties.setEnabled(true);
        properties.setPassword("Demo@12345");
        return properties;
    }
}
