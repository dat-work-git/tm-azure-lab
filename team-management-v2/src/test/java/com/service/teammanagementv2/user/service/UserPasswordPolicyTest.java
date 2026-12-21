package com.service.teammanagementv2.user.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.auth.dto.AuthUserResponse;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.SessionRevocationService;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.dto.UserCreateRequest;
import com.service.teammanagementv2.user.dto.UserResponse;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UserPasswordPolicyTest {

    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final SessionRevocationService revocation = mock(SessionRevocationService.class);
    private final AuditService audit = mock(AuditService.class);
    private final UserService service = new UserService(users, teams, passwordEncoder, revocation, audit);
    private final CurrentUser admin = new CurrentUser(1L, "admin", UserRole.ADMIN, null);

    @Test
    void newlyCreatedAccountDoesNotRequirePasswordChange() {
        Team team = new Team("T1", "Team 1", null);
        ReflectionTestUtils.setField(team, "id", 10L);
        when(teams.findById(10L)).thenReturn(Optional.of(team));
        when(passwordEncoder.encode("Initial@12345")).thenReturn("encoded-password");
        when(users.save(any(UserAccount.class))).thenAnswer(invocation -> {
            UserAccount saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 7L);
            assertThat(saved.isMustChangePassword()).isFalse();
            assertThat(saved.getAuthVersion()).isZero();
            assertThat(saved.getPasswordHash()).isEqualTo("encoded-password");
            return saved;
        });
        UserCreateRequest request = new UserCreateRequest();
        ReflectionTestUtils.setField(request, "username", "member");
        ReflectionTestUtils.setField(request, "password", "Initial@12345");
        ReflectionTestUtils.setField(request, "fullName", "Member");
        ReflectionTestUtils.setField(request, "role", UserRole.USER);
        ReflectionTestUtils.setField(request, "teamId", 10L);

        UserResponse response = service.create(admin, request);

        assertThat(response.isMustChangePassword()).isFalse();
        assertThat(response.getId()).isEqualTo(7L);
        verify(audit).record(1L, "CREATE", "USER", 7L, null, null, null, null, null);
    }

    @Test
    void adminPasswordResetClearsLegacyFlagAndStillRevokesSessions() {
        UserAccount member = legacyMember();
        when(users.findById(7L)).thenReturn(Optional.of(member));
        when(passwordEncoder.encode("Reset@12345")).thenReturn("new-hash");

        service.resetPassword(admin, 7L, "Reset@12345", 0L);

        assertThat(member.isMustChangePassword()).isFalse();
        assertThat(member.getPasswordHash()).isEqualTo("new-hash");
        assertThat(member.getAuthVersion()).isEqualTo(1L);
        verify(revocation).revokeAll("member");
        verify(audit).record(1L, "RESET_PASSWORD", "USER", 7L, null, null, null, null, null);
    }

    @Test
    void nonAdminCannotResetAnotherUsersPassword() {
        CurrentUser leader = new CurrentUser(2L, "leader", UserRole.LEADER, 10L);

        assertThatThrownBy(() -> service.resetPassword(leader, 7L, "Reset@12345", 0L))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.AUTH_FORBIDDEN));

        verifyNoInteractions(users, passwordEncoder, revocation, audit);
    }

    @Test
    void legacyDatabaseFlagIsNeverExposedAsARequirementToClients() {
        UserAccount member = legacyMember();

        assertThat(new AuthUserResponse(member).isMustChangePassword()).isFalse();
        assertThat(new UserResponse(member).isMustChangePassword()).isFalse();
    }

    private UserAccount legacyMember() {
        UserAccount member = new UserAccount(null, "member", "old-hash", "Member", null, null, UserRole.USER);
        ReflectionTestUtils.setField(member, "id", 7L);
        ReflectionTestUtils.setField(member, "version", 0L);
        ReflectionTestUtils.setField(member, "mustChangePassword", true);
        return member;
    }
}
