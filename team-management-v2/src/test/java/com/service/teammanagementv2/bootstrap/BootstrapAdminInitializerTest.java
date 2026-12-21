package com.service.teammanagementv2.bootstrap;

import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.config.BootstrapAdminProperties;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

class BootstrapAdminInitializerTest {

    @Test
    void createsSystemAdminOnlyWhenNoneExists() throws Exception {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        BootstrapAdminProperties properties = properties();
        when(repository.existsByRole(UserRole.SYSTEM_ADMIN)).thenReturn(false);
        when(repository.existsByUsernameIgnoreCase("root")).thenReturn(false);
        when(encoder.encode("a-secure-password")).thenReturn("bcrypt-hash");

        BootstrapAdminInitializer initializer = new BootstrapAdminInitializer(repository, encoder, properties);
        initializer.run(new DefaultApplicationArguments(new String[0]));

        verify(repository).save(any(UserAccount.class));
        assertThat(properties.isEnabled()).isTrue();
    }

    @Test
    void skipsCreationWhenSystemAdminAlreadyExists() throws Exception {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(repository.existsByRole(UserRole.SYSTEM_ADMIN)).thenReturn(true);

        BootstrapAdminInitializer initializer = new BootstrapAdminInitializer(repository, encoder, properties());
        initializer.run(new DefaultApplicationArguments(new String[0]));

        verify(repository, never()).save(any(UserAccount.class));
    }

    private BootstrapAdminProperties properties() {
        BootstrapAdminProperties properties = new BootstrapAdminProperties();
        properties.setEnabled(true);
        properties.setUsername("root");
        properties.setPassword("a-secure-password");
        properties.setFullName("System Administrator");
        return properties;
    }
}
