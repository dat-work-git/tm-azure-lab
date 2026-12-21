package com.service.teammanagementv2.assistant.dto;

import lombok.Getter;

import java.time.LocalDate;

@Getter
public class ScheduleAssistantToolResult {

    private final String status;
    private final LocalDate weekStart;
    private final int requestedCount;
    private final int addedCount;
    private final int alreadyRegisteredCount;
    private final String explanation;

    public ScheduleAssistantToolResult(String status, LocalDate weekStart, int requestedCount,
                                       int addedCount, int alreadyRegisteredCount, String explanation) {
        this.status = status;
        this.weekStart = weekStart;
        this.requestedCount = requestedCount;
        this.addedCount = addedCount;
        this.alreadyRegisteredCount = alreadyRegisteredCount;
        this.explanation = explanation;
    }

    public static ScheduleAssistantToolResult rejected(String explanation) {
        return new ScheduleAssistantToolResult("REJECTED", null, 0, 0, 0, explanation);
    }
}
