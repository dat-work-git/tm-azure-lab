package com.service.teammanagementv2.assistant.service;

import com.service.teammanagementv2.assistant.dto.ScheduleAssistantToolResult;
import com.service.teammanagementv2.common.security.CurrentUser;

import java.util.concurrent.atomic.AtomicReference;

public class AssistantToolOutcome {

    private final CurrentUser currentUser;
    private final boolean scheduleMutationAllowed;
    private final AtomicReference<ScheduleAssistantToolResult> scheduleResult = new AtomicReference<>();

    public AssistantToolOutcome(CurrentUser currentUser, boolean scheduleMutationAllowed) {
        this.currentUser = currentUser;
        this.scheduleMutationAllowed = scheduleMutationAllowed;
    }

    public CurrentUser getCurrentUser() {
        return currentUser;
    }

    public boolean isScheduleMutationAllowed() {
        return scheduleMutationAllowed;
    }

    public ScheduleAssistantToolResult getScheduleResult() {
        return scheduleResult.get();
    }

    public void setScheduleResult(ScheduleAssistantToolResult result) {
        scheduleResult.set(result);
    }
}
