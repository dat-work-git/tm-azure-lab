package com.service.teammanagementv2.assistant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
public class AssistantChatRequest {

    @NotNull
    private UUID requestId;

    @NotBlank
    @Size(max = 1000)
    private String message;
}
