package com.service.teammanagementv2.auth.security;

import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DatabaseAuthenticationProvider implements AuthenticationProvider {

    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DatabaseAuthenticationProvider(
            UserAccountRepository userRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String username = authentication.getName().trim();
        UserAccount account = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

        if (account.getStatus() == UserStatus.LOCKED) {
            throw new LockedException("Account is locked");
        }
        if (account.getStatus() != UserStatus.ACTIVE) {
            throw new DisabledException("Account is inactive");
        }
        if (account.getTeam() != null && !account.getRole().hasDepartmentAccess()
                && !"ACTIVE".equals(account.getTeam().getStatus())) {
            throw new DisabledException("Team is inactive");
        }
        if (!passwordEncoder.matches(authentication.getCredentials().toString(), account.getPasswordHash())) {
            throw new BadCredentialsException("Invalid credentials");
        }

        Long teamId = account.getTeam() == null ? null : account.getTeam().getId();
        CurrentUser currentUser = new CurrentUser(
                account.getId(),
                account.getUsername(),
                account.getRole(),
                teamId,
                account.getAuthVersion(),
                account.getEmail()
        );
        SimpleGrantedAuthority authority = new SimpleGrantedAuthority("ROLE_" + account.getRole().name());
        UsernamePasswordAuthenticationToken authenticated =
                UsernamePasswordAuthenticationToken.authenticated(currentUser, null, List.of(authority));
        return authenticated;
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
