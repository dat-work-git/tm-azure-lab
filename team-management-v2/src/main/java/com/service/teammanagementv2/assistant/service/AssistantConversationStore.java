package com.service.teammanagementv2.assistant.service;

import com.service.teammanagementv2.assistant.config.AssistantProperties;
import com.service.teammanagementv2.assistant.dto.AssistantConversationMessageResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

@Slf4j
@Component
public class AssistantConversationStore {

    private static final String KEY_PREFIX = "tm:v2:assistant:conversation:";
    private static final TypeReference<List<AssistantConversationMessageResponse>> MESSAGE_LIST = new TypeReference<>() { };

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final AssistantProperties properties;

    public AssistantConversationStore(StringRedisTemplate redisTemplate, ObjectMapper objectMapper,
                                      AssistantProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public List<AssistantConversationMessageResponse> load(Long userId, String sessionId) {
        try {
            String json = redisTemplate.opsForValue().get(key(userId, sessionId));
            if (json == null || json.isBlank()) {
                return List.of();
            }
            return objectMapper.readValue(json, MESSAGE_LIST);
        } catch (Exception exception) {
            log.warn("Assistant conversation history could not be loaded");
            return List.of();
        }
    }

    public void append(Long userId, String sessionId, String userMessage, String assistantMessage) {
        List<AssistantConversationMessageResponse> messages = new ArrayList<>(load(userId, sessionId));
        messages.add(new AssistantConversationMessageResponse("USER", userMessage));
        messages.add(new AssistantConversationMessageResponse("ASSISTANT", assistantMessage));
        int maxMessages = Math.max(1, properties.getMaxHistoryTurns()) * 2;
        if (messages.size() > maxMessages) {
            messages = new ArrayList<>(messages.subList(messages.size() - maxMessages, messages.size()));
        }
        try {
            redisTemplate.opsForValue().set(key(userId, sessionId), objectMapper.writeValueAsString(messages),
                    properties.getConversationTtl());
        } catch (Exception exception) {
            log.warn("Assistant conversation history could not be saved");
        }
    }

    private String key(Long userId, String sessionId) {
        return KEY_PREFIX + userId + ":" + hashSessionId(sessionId);
    }

    private String hashSessionId(String sessionId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(sessionId.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
