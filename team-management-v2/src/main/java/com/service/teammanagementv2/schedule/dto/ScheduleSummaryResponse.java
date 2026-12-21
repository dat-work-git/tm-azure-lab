package com.service.teammanagementv2.schedule.dto;

import lombok.Getter;

import java.time.LocalDate;
import java.util.List;

@Getter
public class ScheduleSummaryResponse {

    private final LocalDate weekStart;
    private final Long teamId;
    private final List<ScheduleResponse> schedules;

    public ScheduleSummaryResponse(LocalDate weekStart, Long teamId, List<ScheduleResponse> schedules) {
        this.weekStart = weekStart;
        this.teamId = teamId;
        this.schedules = schedules;
    }
}
