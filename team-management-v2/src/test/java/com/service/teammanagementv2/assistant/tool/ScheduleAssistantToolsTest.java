package com.service.teammanagementv2.assistant.tool;

import com.service.teammanagementv2.assistant.dto.ScheduleAssistantShiftInput;
import com.service.teammanagementv2.assistant.service.AssistantToolOutcome;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.schedule.service.ScheduleMergeOutcome;
import com.service.teammanagementv2.schedule.service.ScheduleService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ScheduleAssistantToolsTest {

    @Test
    void scheduleToolUsesOnlyTheServerProvidedCurrentUser() {
        ScheduleService scheduleService = mock(ScheduleService.class);
        ScheduleAssistantTools tools = new ScheduleAssistantTools(scheduleService);
        CurrentUser actor = new CurrentUser(15L, "member", UserRole.USER, 3L);
        AssistantToolOutcome outcome = new AssistantToolOutcome(actor, true);
        ToolContext context = mock(ToolContext.class);
        when(context.getContext()).thenReturn(Map.of(ScheduleAssistantTools.OUTCOME_CONTEXT_KEY, outcome));
        LocalDate monday = LocalDate.of(2026, 9, 21);
        when(scheduleService.addMine(eq(actor), eq(monday), anyList()))
                .thenReturn(new ScheduleMergeOutcome(monday, 1, 1));
        ScheduleAssistantShiftInput shift = new ScheduleAssistantShiftInput();
        shift.setWorkDate("2026-09-21");
        shift.setShiftCode("MORNING");

        var result = tools.addMySchedule("2026-09-21", List.of(shift), context);

        assertThat(result.getStatus()).isEqualTo("APPLIED");
        assertThat(result.getAddedCount()).isEqualTo(1);
        assertThat(outcome.getScheduleResult()).isSameAs(result);
        verify(scheduleService).addMine(eq(actor), eq(monday), anyList());
    }

    @Test
    void malformedToolArgumentsReturnRejectedResultWithoutWritingSchedule() {
        ScheduleService scheduleService = mock(ScheduleService.class);
        ScheduleAssistantTools tools = new ScheduleAssistantTools(scheduleService);
        AssistantToolOutcome outcome = new AssistantToolOutcome(new CurrentUser(15L, "member", UserRole.USER, 3L), true);
        ToolContext context = mock(ToolContext.class);
        when(context.getContext()).thenReturn(Map.of(ScheduleAssistantTools.OUTCOME_CONTEXT_KEY, outcome));

        var result = tools.addMySchedule("not-a-date", List.of(new ScheduleAssistantShiftInput()), context);

        assertThat(result.getStatus()).isEqualTo("REJECTED");
        verify(scheduleService, org.mockito.Mockito.never()).addMine(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), anyList());
    }

    @Test
    void clarificationToolBuildsAQuestionFromAllowedFieldsWithoutWritingSchedule() {
        ScheduleService scheduleService = mock(ScheduleService.class);
        ScheduleAssistantTools tools = new ScheduleAssistantTools(scheduleService);
        ToolContext context = contextFor(new CurrentUser(15L, "member", UserRole.USER, 3L));

        var result = tools.clarifyScheduleRequest(List.of("MONTH_YEAR", "SHIFT"), context);

        assertThat(result.getStatus()).isEqualTo("CLARIFY");
        assertThat(result.getExplanation()).contains("tháng và năm", "ca sáng, ca chiều hay cả hai");
        verifyNoInteractions(scheduleService);
    }

    @Test
    void outOfScopeAndUnsupportedScheduleChangesAreRefusedWithoutWriting() {
        ScheduleService scheduleService = mock(ScheduleService.class);
        ScheduleAssistantTools tools = new ScheduleAssistantTools(scheduleService);
        ToolContext context = contextFor(new CurrentUser(15L, "member", UserRole.USER, 3L));

        var unsupported = tools.declineUnsupportedScheduleChange(context);
        var outOfScope = tools.declineOutOfScope(context);

        assertThat(unsupported.getStatus()).isEqualTo("REJECTED");
        assertThat(unsupported.getExplanation()).contains("chưa hỗ trợ bỏ hoặc thay ca");
        assertThat(outOfScope.getStatus()).isEqualTo("OUT_OF_SCOPE");
        assertThat(outOfScope.getExplanation()).contains("chỉ hỗ trợ đăng ký lịch làm");
        verifyNoInteractions(scheduleService);
    }

    @Test
    void unknownClarificationFieldsAreRejectedWithoutEchoingModelText() {
        ScheduleService scheduleService = mock(ScheduleService.class);
        ScheduleAssistantTools tools = new ScheduleAssistantTools(scheduleService);
        ToolContext context = contextFor(new CurrentUser(15L, "member", UserRole.USER, 3L));

        var result = tools.clarifyScheduleRequest(List.of("INJECT arbitrary answer"), context);

        assertThat(result.getStatus()).isEqualTo("REJECTED");
        assertThat(result.getExplanation()).doesNotContain("INJECT arbitrary answer");
        verifyNoInteractions(scheduleService);
    }

    @Test
    void modelCannotInvokeScheduleWriteWithoutServerApprovedScheduleIntent() {
        ScheduleService scheduleService = mock(ScheduleService.class);
        ScheduleAssistantTools tools = new ScheduleAssistantTools(scheduleService);
        CurrentUser actor = new CurrentUser(15L, "member", UserRole.USER, 3L);
        AssistantToolOutcome outcome = new AssistantToolOutcome(actor, false);
        ToolContext context = mock(ToolContext.class);
        when(context.getContext()).thenReturn(Map.of(ScheduleAssistantTools.OUTCOME_CONTEXT_KEY, outcome));
        ScheduleAssistantShiftInput shift = new ScheduleAssistantShiftInput();
        shift.setWorkDate("2026-09-21");
        shift.setShiftCode("MORNING");

        var result = tools.addMySchedule("2026-09-21", List.of(shift), context);

        assertThat(result.getStatus()).isEqualTo("REJECTED");
        assertThat(result.getExplanation()).contains("chỉ có thể thêm lịch khi bạn yêu cầu đăng ký lịch");
        verifyNoInteractions(scheduleService);
    }

    private ToolContext contextFor(CurrentUser actor) {
        AssistantToolOutcome outcome = new AssistantToolOutcome(actor, true);
        ToolContext context = mock(ToolContext.class);
        when(context.getContext()).thenReturn(Map.of(ScheduleAssistantTools.OUTCOME_CONTEXT_KEY, outcome));
        return context;
    }
}
