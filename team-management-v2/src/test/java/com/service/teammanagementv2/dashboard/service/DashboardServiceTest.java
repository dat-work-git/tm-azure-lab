package com.service.teammanagementv2.dashboard.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.referencecache.ReferenceDataCacheService;
import com.service.teammanagementv2.contract.repository.ContractRepository;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import com.service.teammanagementv2.schedule.repository.ScheduleWeekRepository;
import com.service.teammanagementv2.schedule.repository.ShiftDefinitionRepository;
import com.service.teammanagementv2.schedule.repository.ShiftDefinitionTimeView;
import com.service.teammanagementv2.schedule.domain.ScheduleEntry;
import com.service.teammanagementv2.schedule.domain.ScheduleWeek;
import com.service.teammanagementv2.schedule.domain.ShiftDefinition;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DashboardServiceTest {

    @Test
    void rejectsOverviewLongerThanOneYear() {
        DashboardService service = service();

        assertThatThrownBy(() -> service.overview(new CurrentUser(1L, "admin", UserRole.ADMIN, null),
                LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 2)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void returnsOneTrendPointPerInclusiveDayAndNullChangesWhenPreviousPeriodIsEmpty() {
        ContractRepository contracts = mock(ContractRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        ShiftDefinitionRepository shifts = mock(ShiftDefinitionRepository.class);
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        when(contracts.findAllByStatusAndClosedDateBetween(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(teams.findAll()).thenReturn(List.of());
        when(users.findAll()).thenReturn(List.of());
        when(shifts.findActiveShiftTimeValues()).thenReturn(List.of());
        when(schedules.findByWeekStart(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(contracts.countByStatus(org.mockito.ArgumentMatchers.any())).thenReturn(1L);
        DashboardService service = new DashboardService(contracts, teams, users, shifts, schedules,
                new RevenueCalculator(), referenceCache());

        var result = service.overview(new CurrentUser(1L, "admin", UserRole.ADMIN, null),
                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 7));

        assertThat(result.getTrend()).hasSize(7);
        assertThat(result.getRevenueChange()).isNull();
        assertThat(result.getContractsChange()).isNull();
        assertThat(result.getContractsInPeriod()).isZero();
        assertThat(result.getActiveContracts()).isEqualTo(1L);
    }

    @Test
    void rejectsTeamFilterForMemberInsteadOfSilentlyReturningPersonalData() {
        DashboardService service = service();

        assertThatThrownBy(() -> service.overview(new CurrentUser(5L, "member", UserRole.USER, 1L),
                LocalDate.of(2026, 9, 21), LocalDate.of(2026, 9, 27), 2L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
    }

    @Test
    void rejectsLeaderWithoutTeamBeforeQueryingReports() {
        DashboardService service = service();

        assertThatThrownBy(() -> service.overview(new CurrentUser(2L, "leader", UserRole.LEADER, null),
                LocalDate.of(2026, 9, 21), LocalDate.of(2026, 9, 27), null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.TEAM_NOT_FOUND);
    }

    @Test
    void returnsOwnTeamPerformanceForLeader() {
        ContractRepository contracts = mock(ContractRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        ShiftDefinitionRepository shifts = mock(ShiftDefinitionRepository.class);
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        Team team = mock(Team.class);
        UserAccount leader = mock(UserAccount.class);
        when(team.getId()).thenReturn(10L);
        when(team.getCode()).thenReturn("T1");
        when(team.getName()).thenReturn("Team 1");
        when(team.getStatus()).thenReturn("ACTIVE");
        when(team.getLeader()).thenReturn(leader);
        when(leader.getId()).thenReturn(2L);
        when(leader.getUsername()).thenReturn("leader");
        when(leader.getFullName()).thenReturn("Team Leader");
        when(leader.getRole()).thenReturn(UserRole.LEADER);
        when(leader.getTeam()).thenReturn(team);
        when(teams.findById(10L)).thenReturn(Optional.of(team));
        when(users.findByTeamIdAndStatusOrderByFullNameAsc(10L, UserStatus.ACTIVE)).thenReturn(List.of(leader));
        when(contracts.findAllByTeamIdAndStatusAndClosedDateBetween(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(contracts.countByTeamIdAndStatus(org.mockito.ArgumentMatchers.eq(10L), org.mockito.ArgumentMatchers.any())).thenReturn(0L);
        when(shifts.findActiveShiftTimeValues()).thenReturn(List.of());
        when(schedules.findByTeamIdAndWeekStart(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(List.of());

        var result = new DashboardService(contracts, teams, users, shifts, schedules, new RevenueCalculator(),
                referenceCache())
                .overview(new CurrentUser(2L, "leader", UserRole.LEADER, 10L),
                        LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 7));

        assertThat(result.getTeamPerformance()).hasSize(1);
        assertThat(result.getTeamPerformance().getFirst().getTeam().getId()).isEqualTo(10L);
        assertThat(result.getTeamPerformance().getFirst().getLeader().getFullName()).isEqualTo("Team Leader");
    }

    @Test
    void excludesAdminMarkedOffShiftFromScheduledDashboardCounts() {
        ContractRepository contracts = mock(ContractRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        ShiftDefinitionRepository shifts = mock(ShiftDefinitionRepository.class);
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        Team team = new Team("T1", "Team 1", "test");
        ReflectionTestUtils.setField(team, "id", 10L);
        UserAccount leader = new UserAccount(team, "leader", "hash", "Leader", null, null, UserRole.LEADER);
        ReflectionTestUtils.setField(leader, "id", 2L);
        team.assignLeader(leader);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        LocalDate weekStart = today.minusDays(today.getDayOfWeek().getValue() - 1L);
        ShiftDefinition shift = mock(ShiftDefinition.class);
        when(shift.getId()).thenReturn(1L);
        when(shift.getCode()).thenReturn("MORNING");
        when(shift.getName()).thenReturn("Buổi sáng");
        when(shift.getStartTime()).thenReturn(LocalTime.of(10, 0));
        when(shift.getEndTime()).thenReturn(LocalTime.of(13, 0));
        ScheduleWeek week = new ScheduleWeek(leader, team, weekStart);
        ScheduleEntry entry = new ScheduleEntry(shift, today, null);
        ReflectionTestUtils.setField(entry, "off", true);
        week.addEntries(List.of(entry));
        when(teams.findById(10L)).thenReturn(Optional.of(team));
        when(users.findByTeamIdOrderByFullNameAsc(10L)).thenReturn(List.of(leader));
        when(users.findByTeamIdAndStatusOrderByFullNameAsc(10L, UserStatus.ACTIVE)).thenReturn(List.of(leader));
        when(contracts.findAllByTeamIdAndStatusAndClosedDateBetween(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(contracts.countByTeamIdAndStatus(10L, com.service.teammanagementv2.contract.domain.ContractStatus.ACTIVE)).thenReturn(0L);
        ShiftDefinitionTimeView shiftTime = mock(ShiftDefinitionTimeView.class);
        when(shiftTime.getId()).thenReturn(1L);
        when(shiftTime.getCode()).thenReturn("MORNING");
        when(shiftTime.getName()).thenReturn("Buổi sáng");
        when(shiftTime.getStartTime()).thenReturn("10:00");
        when(shiftTime.getEndTime()).thenReturn("13:00");
        when(shifts.findActiveShiftTimeValues()).thenReturn(List.of(shiftTime));
        when(schedules.findByTeamIdAndWeekStart(10L, weekStart)).thenReturn(List.of(week));

        var result = new DashboardService(contracts, teams, users, shifts, schedules, new RevenueCalculator(), referenceCache())
                .overview(new CurrentUser(2L, "leader", UserRole.LEADER, 10L), today, today);

        assertThat(result.getStaffScheduled()).isZero();
        assertThat(result.getTodayShifts()).singleElement().satisfies(todayShift -> {
            assertThat(todayShift.getScheduled()).isZero();
            assertThat(todayShift.getMembers()).isEmpty();
        });
        assertThat(result.getTeamPerformance().getFirst().getScheduled()).isZero();
    }

    private DashboardService service() {
        return new DashboardService(mock(ContractRepository.class), mock(TeamRepository.class),
                mock(UserAccountRepository.class), mock(ShiftDefinitionRepository.class),
                mock(ScheduleWeekRepository.class), new RevenueCalculator(), referenceCache());
    }

    private ReferenceDataCacheService referenceCache() {
        ReferenceDataCacheService cache = mock(ReferenceDataCacheService.class);
        when(cache.shiftDefinitions(org.mockito.ArgumentMatchers.any())).thenAnswer(invocation ->
                invocation.<java.util.function.Supplier<List<com.service.teammanagementv2.schedule.dto.ShiftResponse>>>
                        getArgument(0).get());
        return cache;
    }
}
