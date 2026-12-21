package com.service.teammanagementv2.user.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.SessionRevocationService;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.dto.UserAssignmentRequest;
import com.service.teammanagementv2.user.dto.UserUpdateRequest;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UserServiceSecurityTest {

    @Test
    void adminCannotChangeSystemAdminAssignment() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        SessionRevocationService revocation = mock(SessionRevocationService.class);
        UserAccount systemAdmin = new UserAccount(null, "root", "hash", "Root", null, null, UserRole.SYSTEM_ADMIN);
        when(users.findById(7L)).thenReturn(Optional.of(systemAdmin));

        UserService service = new UserService(
                users, teams, mock(PasswordEncoder.class), revocation, mock(AuditService.class)
        );
        UserAssignmentRequest request = new UserAssignmentRequest();
        request.setRole(UserRole.USER);
        request.setTeamId(10L);

        assertThatThrownBy(() -> service.assign(new CurrentUser(1L, "admin", UserRole.ADMIN, null), 7L, request))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(revocation);
    }

    @Test
    void adminCannotChangeAnotherAdminAssignment() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        UserAccount admin = new UserAccount(null, "other-admin", "hash", "Other Admin", null, null, UserRole.ADMIN);
        when(users.findById(8L)).thenReturn(Optional.of(admin));

        UserService service = new UserService(users, teams, mock(PasswordEncoder.class),
                mock(SessionRevocationService.class), mock(AuditService.class));
        UserAssignmentRequest request = new UserAssignmentRequest();
        request.setRole(UserRole.USER);
        request.setTeamId(10L);

        assertThatThrownBy(() -> service.assign(new CurrentUser(1L, "admin", UserRole.ADMIN, null), 8L, request))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void systemAdminCannotDemoteTheLastActiveSystemAdmin() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        SessionRevocationService revocation = mock(SessionRevocationService.class);
        UserAccount systemAdmin = new UserAccount(null, "root", "hash", "Root", null, null, UserRole.SYSTEM_ADMIN);
        ReflectionTestUtils.setField(systemAdmin, "version", 1L);
        when(users.findById(7L)).thenReturn(Optional.of(systemAdmin));
        when(users.findByRoleAndStatusForUpdate(UserRole.SYSTEM_ADMIN, com.service.teammanagementv2.user.domain.UserStatus.ACTIVE)).thenReturn(java.util.List.of(systemAdmin));

        UserService service = new UserService(
                users, teams, mock(PasswordEncoder.class), revocation, mock(AuditService.class)
        );
        UserAssignmentRequest request = new UserAssignmentRequest();
        request.setRole(UserRole.ADMIN);
        request.setExpectedVersion(1L);

        assertThatThrownBy(() -> service.assign(new CurrentUser(7L, "root", UserRole.SYSTEM_ADMIN, null), 7L, request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.USER_LAST_SYSTEM_ADMIN);
    }

    @Test
    void leaderCannotDistinguishForeignUserFromUnknownUserByDetailResponse() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        Team foreignTeam = new Team("T2", "Team 2", "test");
        UserAccount foreignUser = new UserAccount(foreignTeam, "member", "hash", "Member", null, null, UserRole.USER);
        when(users.findById(6L)).thenReturn(Optional.of(foreignUser));
        when(users.findById(999999L)).thenReturn(Optional.empty());
        UserService service = new UserService(users, teams, mock(PasswordEncoder.class),
                mock(SessionRevocationService.class), mock(AuditService.class));
        CurrentUser leader = new CurrentUser(2L, "leader", UserRole.LEADER, 1L);

        assertThatThrownBy(() -> service.get(leader, 6L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.USER_NOT_FOUND);
        assertThatThrownBy(() -> service.get(leader, 999999L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.USER_NOT_FOUND);
    }

    @Test
    void leaderWithoutTeamCannotListUsers() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        UserService service = new UserService(users, mock(TeamRepository.class), mock(PasswordEncoder.class),
                mock(SessionRevocationService.class), mock(AuditService.class));

        assertThatThrownBy(() -> service.list(new CurrentUser(2L, "leader", UserRole.LEADER, null)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.TEAM_NOT_FOUND);
        verifyNoInteractions(users);
    }

    @Test
    void changingEmailRevokesExistingSessions() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        SessionRevocationService revocation = mock(SessionRevocationService.class);
        UserAccount member = new UserAccount(null, "member", "hash", "Member",
                "lvtd2311@gmail.com", null, UserRole.USER);
        ReflectionTestUtils.setField(member, "id", 7L);
        ReflectionTestUtils.setField(member, "version", 0L);
        when(users.findById(7L)).thenReturn(Optional.of(member));
        when(users.findByEmailIgnoreCase("other@gmail.com")).thenReturn(Optional.empty());
        UserService service = new UserService(users, mock(TeamRepository.class), mock(PasswordEncoder.class),
                revocation, mock(AuditService.class));

        service.update(new CurrentUser(1L, "admin", UserRole.ADMIN, null), 7L, updateRequest("other@gmail.com"));

        assertThat(member.getAuthVersion()).isEqualTo(1L);
        verify(revocation).revokeAll("member");
    }

    @Test
    void editingProfileWithoutChangingEmailKeepsSessions() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        SessionRevocationService revocation = mock(SessionRevocationService.class);
        UserAccount member = new UserAccount(null, "member", "hash", "Member",
                "lvtd2311@gmail.com", null, UserRole.USER);
        ReflectionTestUtils.setField(member, "id", 7L);
        ReflectionTestUtils.setField(member, "version", 0L);
        when(users.findById(7L)).thenReturn(Optional.of(member));
        when(users.findByEmailIgnoreCase("lvtd2311@gmail.com")).thenReturn(Optional.of(member));
        UserService service = new UserService(users, mock(TeamRepository.class), mock(PasswordEncoder.class),
                revocation, mock(AuditService.class));

        service.update(new CurrentUser(1L, "admin", UserRole.ADMIN, null), 7L,
                updateRequest("lvtd2311@gmail.com"));

        assertThat(member.getAuthVersion()).isZero();
        verifyNoInteractions(revocation);
    }

    private UserUpdateRequest updateRequest(String email) {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setFullName("Updated Member");
        request.setEmail(email);
        request.setExpectedVersion(0L);
        return request;
    }
}
