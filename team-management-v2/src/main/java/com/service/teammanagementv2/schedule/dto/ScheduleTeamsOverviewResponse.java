package com.service.teammanagementv2.schedule.dto;

import java.time.LocalDate;
import java.util.List;

public record ScheduleTeamsOverviewResponse(LocalDate weekStart, List<TeamOverview> teams) {
    public record TeamOverview(Long teamId, String teamName, long registeredMembers,
                               long totalShifts, List<DayShiftCount> days) { }

    public record DayShiftCount(LocalDate workDate, Long shiftDefinitionId, long count) { }
}
