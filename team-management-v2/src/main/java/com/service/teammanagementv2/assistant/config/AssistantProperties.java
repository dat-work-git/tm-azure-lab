package com.service.teammanagementv2.assistant.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.assistant")
public class AssistantProperties {

    private boolean enabled;
    private String allowedEmail;
    private Duration conversationTtl = Duration.ofMinutes(30);
    private int maxHistoryTurns = 6;
    private int maxMessageLength = 1000;
}
