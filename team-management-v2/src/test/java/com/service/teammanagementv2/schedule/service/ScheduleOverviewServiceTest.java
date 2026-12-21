package com.service.teammanagementv2.schedule.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.schedule.repository.ScheduleWeekRepository;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.repository.TeamRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ScheduleOverviewServiceTest {
    private final ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private final ScheduleOverviewService service = new ScheduleOverviewService(schedules, teams);
    private final LocalDate monday = LocalDate.of(2026, 11, 2);

    @Test
    void includesEmptyTeamAndCountsOnlyRegisteredShifts() {
        Team first = team(1L, "Team 1");
        Team empty = team(2L, "Team 2");
        var members = mock(ScheduleWeekRepository.TeamRegisteredCount.class);
        when(members.getTeamId()).thenReturn(1L);
        when(members.getRegisteredMembers()).thenReturn(2L);
        var morning = mock(ScheduleWeekRepository.TeamDayShiftCount.class);
        when(morning.getTeamId()).thenReturn(1L);
        when(morning.getWorkDate()).thenReturn(monday);
        when(morning.getShiftDefinitionId()).thenReturn(1L);
        when(morning.getShiftCount()).thenReturn(2L);
        when(schedules.countRegisteredMembersByTeam(monday)).thenReturn(List.of(members));
        when(schedules.countShiftsByTeamAndDay(monday)).thenReturn(List.of(morning));
        when(teams.findAll()).thenReturn(List.of(empty, first));

        var result = service.allTeams(new CurrentUser(9L, "admin", UserRole.ADMIN, null), monday);

        assertThat(result.teams()).hasSize(2);
        assertThat(result.teams().get(0).teamName()).isEqualTo("Team 1");
        assertThat(result.teams().get(0).registeredMembers()).isEqualTo(2);
        assertThat(result.teams().get(0).totalShifts()).isEqualTo(2);
        assertThat(result.teams().get(1).teamName()).isEqualTo("Team 2");
        assertThat(result.teams().get(1).registeredMembers()).isZero();
        assertThat(result.teams().get(1).totalShifts()).isZero();
    }

    @Test
    void leaderCannotFetchDepartmentOverview() {
        assertThatThrownBy(() -> service.allTeams(new CurrentUser(2L, "leader", UserRole.LEADER, 1L), monday))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        verifyNoInteractions(schedules, teams);
    }

    private Team team(Long id, String name) {
        Team team = new Team("T" + id, name, "");
        ReflectionTestUtils.setField(team, "id", id);
        return team;
    }
}
