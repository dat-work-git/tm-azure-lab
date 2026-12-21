package com.service.teammanagementv2.assistant.dto;

import lombok.Getter;

@Getter
public class AssistantStatusResponse {

    private final boolean enabled;

    public AssistantStatusResponse(boolean enabled) {
        this.enabled = enabled;
    }
}
