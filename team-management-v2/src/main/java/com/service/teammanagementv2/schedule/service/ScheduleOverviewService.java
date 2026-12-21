package com.service.teammanagementv2.schedule.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.schedule.dto.ScheduleTeamsOverviewResponse;
import com.service.teammanagementv2.schedule.repository.ScheduleWeekRepository;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.repository.TeamRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class ScheduleOverviewService {
    private final ScheduleWeekRepository schedules;
    private final TeamRepository teams;

    public ScheduleOverviewService(ScheduleWeekRepository schedules, TeamRepository teams) {
        this.schedules = schedules;
        this.teams = teams;
    }

    public ScheduleTeamsOverviewResponse allTeams(CurrentUser actor, LocalDate weekStart) {
        if (!actor.getRole().hasDepartmentAccess()) throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        if (weekStart == null || weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new BusinessException(ErrorCode.SCHEDULE_INVALID_WEEK);
        }

        Map<Long, Long> registered = new HashMap<>();
        for (var count : schedules.countRegisteredMembersByTeam(weekStart)) {
            registered.put(count.getTeamId(), count.getRegisteredMembers());
        }
        Map<Long, List<ScheduleTeamsOverviewResponse.DayShiftCount>> byTeam = new HashMap<>();
        for (var count : schedules.countShiftsByTeamAndDay(weekStart)) {
            byTeam.computeIfAbsent(count.getTeamId(), ignored -> new ArrayList<>())
                    .add(new ScheduleTeamsOverviewResponse.DayShiftCount(
                            count.getWorkDate(), count.getShiftDefinitionId(), count.getShiftCount()));
        }
        Map<Long, Team> directory = new HashMap<>();
        for (Team team : teams.findAll()) directory.put(team.getId(), team);
        List<Long> ids = new ArrayList<>();
        for (Team team : directory.values()) {
            if ("ACTIVE".equals(team.getStatus()) || byTeam.containsKey(team.getId())) ids.add(team.getId());
        }
        for (Long teamId : byTeam.keySet()) if (!ids.contains(teamId)) ids.add(teamId);
        ids.sort(Comparator.comparing(id -> directory.containsKey(id)
                ? directory.get(id).getName() : id == null ? "Ban quản lý" : "Team " + id,
                String.CASE_INSENSITIVE_ORDER));

        List<ScheduleTeamsOverviewResponse.TeamOverview> rows = ids.stream().map(id -> {
            List<ScheduleTeamsOverviewResponse.DayShiftCount> days = byTeam.getOrDefault(id, List.of()).stream()
                    .sorted(Comparator.comparing(ScheduleTeamsOverviewResponse.DayShiftCount::workDate)
                            .thenComparing(ScheduleTeamsOverviewResponse.DayShiftCount::shiftDefinitionId))
                    .toList();
            long total = days.stream().mapToLong(ScheduleTeamsOverviewResponse.DayShiftCount::count).sum();
            return new ScheduleTeamsOverviewResponse.TeamOverview(id,
                    directory.containsKey(id) ? directory.get(id).getName() : id == null ? "Ban quản lý" : "Team " + id,
                    registered.getOrDefault(id, 0L), total, days);
        }).toList();
        return new ScheduleTeamsOverviewResponse(weekStart, rows);
    }
}
