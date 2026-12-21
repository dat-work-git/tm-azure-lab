package com.service.teammanagementv2.dailyreport.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.dailyreport.domain.DailyReport;
import com.service.teammanagementv2.dailyreport.repository.DailyReportRepository;
import com.service.teammanagementv2.notification.service.NotificationService;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DailyReportTeamScopeTest {
    private final DailyReportRepository reports = mock(DailyReportRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private final DailyReportWindowPolicy window = mock(DailyReportWindowPolicy.class);
    private final DailyReportService service = new DailyReportService(reports, users, teams, window,
            mock(AuditService.class), mock(NotificationService.class));
    private final LocalDate today = LocalDate.of(2026,10,24);

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4})
    void adminOverviewQueriesOnlyTheRequestedTeam(Long teamId) {
        when(teams.existsById(teamId)).thenReturn(true);
        when(window.businessDate()).thenReturn(today);
        when(users.findEligibleReportUsers(UserStatus.ACTIVE, List.of(UserRole.LEADER, UserRole.USER), teamId)).thenReturn(List.of());

        var overview = service.overviewToday(new CurrentUser(1L,"admin",UserRole.ADMIN,null), teamId);

        assertThat(overview.getTeamId()).isEqualTo(teamId);
        assertThat(overview.getEligibleCount()).isZero();
        assertThat(overview.getSubmittedCount()).isZero();
        verify(users).findEligibleReportUsers(UserStatus.ACTIVE, List.of(UserRole.LEADER, UserRole.USER), teamId);
    }

    @Test
    void reportFromAnOldForeignTeamIsExcludedFromCurrentTeamTotals() {
        Team current = new Team("T1","Team 1",null);
        Team previous = new Team("T2","Team 2",null);
        ReflectionTestUtils.setField(current,"id",1L);
        ReflectionTestUtils.setField(previous,"id",2L);
        UserAccount user = new UserAccount(current,"member","hash","Member",null,null,UserRole.USER);
        ReflectionTestUtils.setField(user,"id",7L);
        DailyReport oldReport = new DailyReport(user, previous, today);
        oldReport.updateCounts(99,99,99,99,99,99);
        when(teams.existsById(1L)).thenReturn(true);
        when(window.businessDate()).thenReturn(today);
        when(users.findEligibleReportUsers(UserStatus.ACTIVE,List.of(UserRole.LEADER,UserRole.USER),1L)).thenReturn(List.of(user));
        when(reports.findByUserIdInAndReportDate(List.of(7L),today)).thenReturn(List.of(oldReport));

        var overview = service.overviewToday(new CurrentUser(1L,"admin",UserRole.ADMIN,null),1L);

        assertThat(overview.getSubmittedCount()).isZero();
        assertThat(overview.getSpamCount()).isZero();
        assertThat(overview.getMissingCount()).isEqualTo(1);
    }

    @Test
    void leaderCannotRequestAnotherTeamsOverviewOrRoster() {
        CurrentUser leader = new CurrentUser(2L,"leader",UserRole.LEADER,1L);
        assertThatThrownBy(() -> service.overviewToday(leader,2L)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        assertThatThrownBy(() -> service.submissionsToday(leader,2L,0,20)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        assertThatThrownBy(() -> service.list(leader,today,today,2L,null,0,20)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
    }

    @Test
    void memberCannotUseManagerOverviewOrReadAnotherUsersHistory() {
        CurrentUser member = new CurrentUser(7L,"member",UserRole.USER,1L);
        assertThatThrownBy(() -> service.overviewToday(member,1L)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        assertThatThrownBy(() -> service.list(member,today,today,1L,8L,0,20)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
    }
}
