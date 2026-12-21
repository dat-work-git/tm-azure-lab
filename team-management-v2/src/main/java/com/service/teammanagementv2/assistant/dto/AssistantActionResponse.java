package com.service.teammanagementv2.assistant.dto;

import lombok.Getter;

import java.time.LocalDate;

@Getter
public class AssistantActionResponse {

    private final String type;
    private final String status;
    private final LocalDate weekStart;
    private final int addedCount;
    private final int alreadyRegisteredCount;

    public AssistantActionResponse(String type, String status, LocalDate weekStart,
                                   int addedCount, int alreadyRegisteredCount) {
        this.type = type;
        this.status = status;
        this.weekStart = weekStart;
        this.addedCount = addedCount;
        this.alreadyRegisteredCount = alreadyRegisteredCount;
    }

    public static AssistantActionResponse none() {
        return new AssistantActionResponse("NONE", "NOT_APPLIED", null, 0, 0);
    }

    public static AssistantActionResponse status(String status) {
        return new AssistantActionResponse("NONE", status, null, 0, 0);
    }
}
