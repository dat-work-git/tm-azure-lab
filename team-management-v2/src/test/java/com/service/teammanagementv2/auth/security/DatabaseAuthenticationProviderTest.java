package com.service.teammanagementv2.auth.security;

import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import com.service.teammanagementv2.user.domain.UserStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DatabaseAuthenticationProviderTest {

    @Test
    void legacyPasswordChangeFlagDoesNotBlockLoginOrEnterNewSessionDetails() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccount member = legacyMember();
        when(users.findByUsernameIgnoreCase("member")).thenReturn(Optional.of(member));
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        DatabaseAuthenticationProvider provider = new DatabaseAuthenticationProvider(users, passwordEncoder);

        var authentication = provider.authenticate(new UsernamePasswordAuthenticationToken("member", "secret"));

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getDetails()).isNull();
        assertThat(((CurrentUser) authentication.getPrincipal()).getUsername()).isEqualTo("member");
    }

    @Test
    void legacyPasswordChangeFlagDoesNotBypassPasswordVerification() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        when(users.findByUsernameIgnoreCase("member")).thenReturn(Optional.of(legacyMember()));
        DatabaseAuthenticationProvider provider = new DatabaseAuthenticationProvider(users, passwordEncoder);

        assertThatThrownBy(() -> provider.authenticate(new UsernamePasswordAuthenticationToken("member", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void legacyPasswordChangeFlagDoesNotBypassAccountLock() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccount member = legacyMember();
        member.changeStatus(UserStatus.LOCKED);
        when(users.findByUsernameIgnoreCase("member")).thenReturn(Optional.of(member));
        DatabaseAuthenticationProvider provider = new DatabaseAuthenticationProvider(users, passwordEncoder);

        assertThatThrownBy(() -> provider.authenticate(new UsernamePasswordAuthenticationToken("member", "secret")))
                .isInstanceOf(LockedException.class);
    }

    @Test
    void storesVerifiedEmailInAuthenticatedPrincipal() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccount member = new UserAccount(null, "member", "hash", "Member",
                " LvTD2311@GMAIL.COM ", null, UserRole.USER);
        when(users.findByUsernameIgnoreCase("member")).thenReturn(Optional.of(member));
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        DatabaseAuthenticationProvider provider = new DatabaseAuthenticationProvider(users, passwordEncoder);

        var authentication = provider.authenticate(
                new UsernamePasswordAuthenticationToken("member", "secret"));

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(((CurrentUser) authentication.getPrincipal()).getEmail()).isEqualTo("lvtd2311@gmail.com");
    }

    private UserAccount legacyMember() {
        UserAccount member = new UserAccount(null, "member", "hash", "Member", null, null, UserRole.USER);
        ReflectionTestUtils.setField(member, "mustChangePassword", true);
        return member;
    }
}
