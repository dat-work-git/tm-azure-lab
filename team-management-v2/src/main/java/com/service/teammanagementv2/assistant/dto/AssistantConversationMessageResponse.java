package com.service.teammanagementv2.assistant.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AssistantConversationMessageResponse {

    private String role;
    private String content;

    public AssistantConversationMessageResponse(String role, String content) {
        this.role = role;
        this.content = content;
    }
}
