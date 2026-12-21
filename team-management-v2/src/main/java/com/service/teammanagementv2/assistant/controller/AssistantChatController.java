package com.service.teammanagementv2.assistant.controller;

import com.service.teammanagementv2.assistant.dto.AssistantChatRequest;
import com.service.teammanagementv2.assistant.dto.AssistantChatResponse;
import com.service.teammanagementv2.assistant.dto.AssistantConversationMessageResponse;
import com.service.teammanagementv2.assistant.dto.AssistantStatusResponse;
import com.service.teammanagementv2.assistant.service.AssistantChatService;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.CurrentUserProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/service/assistant")
public class AssistantChatController {

    private final AssistantChatService assistantChatService;
    private final CurrentUserProvider currentUserProvider;

    public AssistantChatController(AssistantChatService assistantChatService,
                                   CurrentUserProvider currentUserProvider) {
        this.assistantChatService = assistantChatService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/status")
    public AssistantStatusResponse status() {
        return assistantChatService.status(currentUserProvider.getRequiredUser());
    }

    @GetMapping("/conversation")
    public List<AssistantConversationMessageResponse> conversation(HttpServletRequest request) {
        CurrentUser actor = currentUserProvider.getRequiredUser();
        return assistantChatService.conversation(actor, sessionId(request));
    }

    @PostMapping("/chat")
    public AssistantChatResponse chat(@Valid @RequestBody AssistantChatRequest request,
                                      HttpServletRequest servletRequest) {
        CurrentUser actor = currentUserProvider.getRequiredUser();
        String sessionId = sessionId(servletRequest);
        if (sessionId == null) {
            sessionId = "request:" + UUID.randomUUID();
        }
        return assistantChatService.chat(actor, sessionId, request);
    }

    private String sessionId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session == null ? null : session.getId();
    }
}
