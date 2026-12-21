package com.service.teammanagementv2.assistant.service;

import com.service.teammanagementv2.assistant.config.AssistantProperties;
import com.service.teammanagementv2.assistant.dto.AssistantChatRequest;
import com.service.teammanagementv2.assistant.dto.AssistantConversationMessageResponse;
import com.service.teammanagementv2.assistant.dto.ScheduleAssistantToolResult;
import com.service.teammanagementv2.assistant.tool.ScheduleAssistantTools;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AssistantChatServiceTest {

    @SuppressWarnings("unchecked")
    private final ObjectProvider<ChatClient.Builder> builderProvider = mock(ObjectProvider.class);
    private final ScheduleAssistantTools scheduleTools = mock(ScheduleAssistantTools.class);
    private final AssistantConversationStore conversationStore = mock(AssistantConversationStore.class);
    private final AssistantProperties properties = new AssistantProperties();

    @Test
    void allowsTheConfiguredEmailForMembersAndLeaders() {
        properties.setEnabled(true);
        properties.setAllowedEmail(" lvtd2311@gmail.com ");
        when(builderProvider.getIfAvailable()).thenReturn(mock(ChatClient.Builder.class));
        AssistantChatService service = service();

        assertThat(service.status(user(UserRole.USER, "LVTD2311@GMAIL.COM")).isEnabled()).isTrue();
        assertThat(service.status(user(UserRole.LEADER, "lvtd2311@gmail.com")).isEnabled()).isTrue();
    }

    @Test
    void deniesOtherEmailsAndRolesBeforeAccessingTheModel() {
        properties.setEnabled(true);
        properties.setAllowedEmail("lvtd2311@gmail.com");
        AssistantChatService service = service();

        assertThat(service.status(user(UserRole.USER, "other@gmail.com")).isEnabled()).isFalse();
        assertThat(service.status(user(UserRole.LEADER, "other@gmail.com")).isEnabled()).isFalse();
        assertThat(service.status(user(UserRole.LEADER, null)).isEnabled()).isFalse();
        assertThat(service.status(user(UserRole.ADMIN, "lvtd2311@gmail.com")).isEnabled()).isFalse();
        assertThat(service.status(user(UserRole.SYSTEM_ADMIN, "lvtd2311@gmail.com")).isEnabled()).isFalse();
        assertThat(service.conversation(user(UserRole.USER, "other@gmail.com"), "session")).isEmpty();

        AssistantChatRequest request = new AssistantChatRequest();
        request.setRequestId(UUID.randomUUID());
        request.setMessage("Đăng ký ca sáng tuần sau");
        assertThatThrownBy(() -> service.chat(user(UserRole.USER, "other@gmail.com"), "session", request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        assertThatThrownBy(() -> service.chat(user(UserRole.ADMIN, "lvtd2311@gmail.com"), "session", request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        verifyNoInteractions(builderProvider, conversationStore, scheduleTools);
    }

    @Test
    void blankAllowlistFailsClosed() {
        properties.setEnabled(true);
        properties.setAllowedEmail(" ");

        assertThat(service().status(user(UserRole.USER, "lvtd2311@gmail.com")).isEnabled()).isFalse();
        verifyNoInteractions(builderProvider);
    }

    @Test
    void systemPromptRestrictsTheAssistantToScheduleRegistration() {
        when(conversationStore.load(7L, "session")).thenReturn(List.of());

        var messages = service().buildMessages(user(UserRole.USER, "lvtd2311@gmail.com"),
                "session", "Toán cấp 3 có khó không?");
        String prompt = ((SystemMessage) messages.get(0)).getText();

        assertThat(prompt).contains("CHỈ đăng ký thêm lịch làm", "Không trả lời kiến thức chung",
                "Với yêu cầu ngoài phạm vi", "không giải đáp nội dung đó");
    }

    @Test
    void noToolFallbackIsScheduleScoped() {
        AssistantChatService service = service();

        assertThat(service.fallbackMessage(null))
                .isEqualTo("Mình chỉ hỗ trợ đăng ký thêm ca làm cho chính bạn. " +
                        "Nếu muốn đăng ký, hãy nói rõ tuần, ngày và ca sáng/chiều nhé.");
        assertThat(service.fallbackMessage(new ScheduleAssistantToolResult(
                "APPLIED", java.time.LocalDate.of(2026, 10, 5), 1, 1, 0, "Đã thêm 1 ca.")))
                .contains("Đã thêm 1 ca");
    }

    @Test
    void toolOutcomesProduceServerOwnedClarificationAndRefusalMessages() {
        AssistantChatService service = service();

        assertThat(service.fallbackMessage(new ScheduleAssistantToolResult(
                "CLARIFY", null, 0, 0, 0, "Bạn muốn đăng ký tuần nào?")))
                .isEqualTo("Bạn muốn đăng ký tuần nào?");
        assertThat(service.fallbackMessage(new ScheduleAssistantToolResult(
                "OUT_OF_SCOPE", null, 0, 0, 0, "Mình chỉ hỗ trợ đăng ký lịch làm trong ứng dụng IFD.")))
                .isEqualTo("Mình chỉ hỗ trợ đăng ký lịch làm trong ứng dụng IFD.");
    }

    @Test
    void clarificationTurnIsIncludedWhenTheUserAnswersOnTheNextTurn() {
        when(conversationStore.load(7L, "session")).thenReturn(List.of(
                new AssistantConversationMessageResponse("USER", "đăng ký lịch bắt đầu ngày 19"),
                new AssistantConversationMessageResponse("ASSISTANT", "Ngày 19 thuộc tháng và năm nào?")));

        var messages = service().buildMessages(user(UserRole.USER, "lvtd2311@gmail.com"),
                "session", "tháng 10 năm 2026");

        assertThat(messages).hasSize(4);
        assertThat(messages.get(1).getText()).contains("đăng ký lịch bắt đầu ngày 19");
        assertThat(messages.get(2).getText()).contains("Ngày 19 thuộc tháng và năm nào?");
        assertThat(messages.get(3).getText()).contains("tháng 10 năm 2026");
    }

    @Test
    void promptRequiresToolBasedClarificationAndNeverAllowsScheduleRemoval() {
        String prompt = ((SystemMessage) service().buildMessages(user(UserRole.USER, "lvtd2311@gmail.com"),
                null, "đăng ký lịch").getFirst()).getText();

        assertThat(prompt).contains("clarify_schedule_request", "decline_out_of_scope",
                "decline_unsupported_schedule_change", "tuyệt đối không xóa ca đã tồn tại");
    }

    @Test
    void onlyScheduleRequestsOrRepliesToPendingQuestionsMayReachTheWriteTool() {
        AssistantChatService service = service();
        var pending = List.of(new AssistantConversationMessageResponse(
                "ASSISTANT", "Ngày bạn nói thuộc tháng và năm nào? Ví dụ: 19/10/2026."));
        var completed = List.of(new AssistantConversationMessageResponse("ASSISTANT", "Đã thêm 2 ca."));

        assertThat(service.hasScheduleIntent("Đăng ký ca sáng tuần sau")).isTrue();
        assertThat(service.hasScheduleIntent("ĐĂNG KÝ CA SÁNG TUẦN SAU")).isTrue();
        assertThat(service.hasScheduleIntent("Toán cấp 3 có khó không?")).isFalse();
        assertThat(service.isAnswerToPendingClarification(pending)).isTrue();
        assertThat(service.isAnswerToPendingClarification(completed)).isFalse();
    }

    private AssistantChatService service() {
        return new AssistantChatService(builderProvider, scheduleTools, conversationStore, properties, Clock.systemUTC());
    }

    private CurrentUser user(UserRole role, String email) {
        return new CurrentUser(7L, "member", role, 2L, 0L, email);
    }
}
