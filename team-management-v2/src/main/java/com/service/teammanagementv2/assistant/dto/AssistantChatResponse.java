package com.service.teammanagementv2.assistant.dto;

import lombok.Getter;

import java.util.UUID;

@Getter
public class AssistantChatResponse {

    private final UUID requestId;
    private final String message;
    private final AssistantActionResponse action;

    public AssistantChatResponse(UUID requestId, String message, AssistantActionResponse action) {
        this.requestId = requestId;
        this.message = message;
        this.action = action;
    }
}
