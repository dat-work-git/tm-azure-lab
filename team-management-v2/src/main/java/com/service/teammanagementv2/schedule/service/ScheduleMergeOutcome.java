package com.service.teammanagementv2.schedule.service;

import lombok.Getter;

import java.time.LocalDate;

@Getter
public class ScheduleMergeOutcome {

    private final LocalDate weekStart;
    private final int requestedCount;
    private final int addedCount;
    private final int alreadyRegisteredCount;

    public ScheduleMergeOutcome(LocalDate weekStart, int requestedCount, int addedCount) {
        this.weekStart = weekStart;
        this.requestedCount = requestedCount;
        this.addedCount = addedCount;
        this.alreadyRegisteredCount = requestedCount - addedCount;
    }
}
