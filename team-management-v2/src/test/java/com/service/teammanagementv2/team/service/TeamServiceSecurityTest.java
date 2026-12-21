package com.service.teammanagementv2.team.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.SessionRevocationService;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.referencecache.ReferenceDataCacheService;
import com.service.teammanagementv2.team.dto.TeamResponse;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;

class TeamServiceSecurityTest {

    @Test
    void changingLeaderRevokesOldAndNewLeaderSessions() {
        TeamRepository teams = mock(TeamRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        AuditService audit = mock(AuditService.class);
        SessionRevocationService revocation = mock(SessionRevocationService.class);
        Team team = new Team("T1", "Team 1", "test");
        ReflectionTestUtils.setField(team, "id", 10L);
        ReflectionTestUtils.setField(team, "version", 0L);
        UserAccount oldLeader = new UserAccount(team, "old.leader", "hash", "Old", null, null, UserRole.LEADER);
        UserAccount newLeader = new UserAccount(team, "new.leader", "hash", "New", null, null, UserRole.USER);
        ReflectionTestUtils.setField(oldLeader, "id", 11L);
        ReflectionTestUtils.setField(newLeader, "id", 12L);
        when(teams.findById(10L)).thenReturn(Optional.of(team));
        when(users.findById(12L)).thenReturn(Optional.of(newLeader));
        when(users.findByTeamIdAndRoleAndStatus(10L, UserRole.LEADER, UserStatus.ACTIVE))
                .thenReturn(Optional.of(oldLeader));
        when(users.findByTeamIdOrderByFullNameAsc(10L)).thenReturn(java.util.List.of(oldLeader, newLeader));

        TeamService service = new TeamService(teams, users, audit, revocation, mock(ReferenceDataCacheService.class));
        service.assignLeader(new CurrentUser(1L, "admin", UserRole.ADMIN, null), 10L, 12L, 0L);

        verify(revocation).revokeAll("old.leader");
        verify(revocation).revokeAll("new.leader");
    }

    @Test
    void teamStatusChangeBumpsMemberAuthVersionForRedisFailureSafety() {
        TeamRepository teams = mock(TeamRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        SessionRevocationService revocation = mock(SessionRevocationService.class);
        Team team = new Team("T1", "Team 1", "test");
        ReflectionTestUtils.setField(team, "id", 10L);
        ReflectionTestUtils.setField(team, "version", 0L);
        UserAccount member = new UserAccount(team, "member", "hash", "Member", null, null, UserRole.USER);
        when(teams.findById(10L)).thenReturn(Optional.of(team));
        when(users.findByTeamIdOrderByFullNameAsc(10L)).thenReturn(java.util.List.of(member));

        TeamService service = new TeamService(teams, users, mock(AuditService.class), revocation,
                mock(ReferenceDataCacheService.class));
        service.changeStatus(new CurrentUser(1L, "admin", UserRole.ADMIN, null), 10L, "INACTIVE", 0L);

        assertThat(member.getAuthVersion()).isEqualTo(1L);
        verify(revocation).revokeAll("member");
    }

    @Test
    void leaderCannotDistinguishForeignTeamFromUnknownTeamByDetailResponse() {
        TeamRepository teams = mock(TeamRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        Team foreignTeam = new Team("T2", "Team 2", "test");
        when(teams.findById(2L)).thenReturn(Optional.of(foreignTeam));
        when(teams.findById(999999L)).thenReturn(Optional.empty());
        TeamService service = new TeamService(teams, users, mock(AuditService.class),
                mock(SessionRevocationService.class), mock(ReferenceDataCacheService.class));
        CurrentUser leader = new CurrentUser(2L, "leader", UserRole.LEADER, 1L);

        assertThatThrownBy(() -> service.get(leader, 2L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.TEAM_NOT_FOUND);
        assertThatThrownBy(() -> service.get(leader, 999999L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.TEAM_NOT_FOUND);
    }

    @Test
    void unassignedLeaderCannotFallBackToListingAllTeams() {
        TeamRepository teams = mock(TeamRepository.class);
        TeamService service = new TeamService(teams, mock(UserAccountRepository.class),
                mock(AuditService.class), mock(SessionRevocationService.class),
                mock(ReferenceDataCacheService.class));

        assertThatThrownBy(() -> service.list(new CurrentUser(2L, "leader", UserRole.LEADER, null)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.TEAM_NOT_FOUND);
        verify(teams, never()).findByStatusOrderByNameAsc("ACTIVE");
    }

    @Test
    void memberGetsOnlyTheirTeamFromSharedCachedTeamCatalog() {
        TeamRepository teams = mock(TeamRepository.class);
        ReferenceDataCacheService cache = mock(ReferenceDataCacheService.class);
        when(cache.teamOptions(org.mockito.ArgumentMatchers.any())).thenReturn(java.util.List.of(
                new TeamResponse(1L, "T1", "Team 1", null, "ACTIVE", 1L, null),
                new TeamResponse(2L, "T2", "Team 2", null, "ACTIVE", 1L, null)
        ));
        TeamService service = new TeamService(teams, mock(UserAccountRepository.class), mock(AuditService.class),
                mock(SessionRevocationService.class), cache);

        var result = service.list(new CurrentUser(5L, "member", UserRole.USER, 2L));

        assertThat(result).extracting(TeamResponse::getId).containsExactly(2L);
    }
}
