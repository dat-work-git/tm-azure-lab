package com.service.teammanagementv2.assistant.tool;

import com.service.teammanagementv2.assistant.dto.ScheduleAssistantShiftInput;
import com.service.teammanagementv2.assistant.dto.ScheduleAssistantToolResult;
import com.service.teammanagementv2.assistant.service.AssistantToolOutcome;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.schedule.dto.ScheduleAddEntryRequest;
import com.service.teammanagementv2.schedule.service.ScheduleMergeOutcome;
import com.service.teammanagementv2.schedule.service.ScheduleService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class ScheduleAssistantTools {

    public static final String OUTCOME_CONTEXT_KEY = "assistantToolOutcome";
    private static final String INVALID_SCHEDULE_MESSAGE = "Chưa ghi lịch. Ngày đầu tuần phải là thứ Hai, " +
            "ngày phải thuộc tuần và ca phải hợp lệ. Bạn vui lòng nói rõ tuần, ngày và ca sáng/chiều.";
    private static final String OUT_OF_SCOPE_MESSAGE = "Mình chỉ hỗ trợ đăng ký lịch làm trong ứng dụng IFD.";
    private static final String UNSUPPORTED_CHANGE_MESSAGE = "Mình hiện chỉ hỗ trợ thêm ca mới, chưa hỗ trợ bỏ hoặc thay ca đã đăng ký. " +
            "Mình chưa lưu thay đổi nào.";

    private final ScheduleService scheduleService;

    public ScheduleAssistantTools(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @Tool(
            name = "add_my_schedule",
            description = "Thêm các ca làm vào lịch của chính người đang đăng nhập. " +
                    "Chỉ gọi khi tuần, ngày và ca đã rõ; không xóa hoặc thay lịch; không đăng ký thay người khác.",
            returnDirect = false
    )
    public ScheduleAssistantToolResult addMySchedule(
            @ToolParam(description = "Ngày thứ Hai bắt đầu tuần theo định dạng YYYY-MM-DD") String weekStart,
            @ToolParam(description = "Các ca cần thêm; workDate theo YYYY-MM-DD, shiftCode chỉ MORNING hoặc AFTERNOON")
            List<ScheduleAssistantShiftInput> entries,
            ToolContext toolContext
    ) {
        AssistantToolOutcome outcome = getOutcome(toolContext);
        if (!outcome.isScheduleMutationAllowed()) {
            return record(outcome, ScheduleAssistantToolResult.rejected(
                    "Mình chỉ có thể thêm lịch khi bạn yêu cầu đăng ký lịch làm hoặc trả lời câu hỏi làm rõ về lịch."));
        }
        if (entries == null || entries.isEmpty()) {
            return record(outcome, ScheduleAssistantToolResult.rejected(INVALID_SCHEDULE_MESSAGE));
        }

        LocalDate parsedWeekStart;
        List<ScheduleAddEntryRequest> additions;
        try {
            parsedWeekStart = LocalDate.parse(weekStart);
            additions = entries.stream().map(this::toScheduleEntry).toList();
        } catch (DateTimeParseException | NullPointerException exception) {
            return record(outcome, ScheduleAssistantToolResult.rejected(INVALID_SCHEDULE_MESSAGE));
        }

        try {
            CurrentUser actor = outcome.getCurrentUser();
            ScheduleMergeOutcome result = scheduleService.addMine(actor, parsedWeekStart, additions);
            String status = result.getAddedCount() > 0 ? "APPLIED" : "NO_CHANGE";
            String explanation = status.equals("APPLIED")
                    ? "Đã thêm " + result.getAddedCount() + " ca vào lịch."
                    : "Các ca được yêu cầu đã có trong lịch; không có thay đổi mới.";
            return record(outcome, new ScheduleAssistantToolResult(status, result.getWeekStart(),
                    result.getRequestedCount(), result.getAddedCount(), result.getAlreadyRegisteredCount(), explanation));
        } catch (BusinessException exception) {
            if (exception.getErrorCode() == ErrorCode.SCHEDULE_INVALID_WEEK
                    || exception.getErrorCode() == ErrorCode.SCHEDULE_DATE_OUT_OF_WEEK
                    || exception.getErrorCode() == ErrorCode.REQUEST_BAD_FORMAT) {
                return record(outcome, ScheduleAssistantToolResult.rejected(INVALID_SCHEDULE_MESSAGE));
            }
            if (exception.getErrorCode() == ErrorCode.SCHEDULE_REGISTRATION_CLOSED) {
                return record(outcome, ScheduleAssistantToolResult.rejected(
                        "Đã hết thời gian đăng ký lịch cho tuần này. Bạn có thể xem lịch nhưng chưa thể lưu thay đổi."));
            }
            throw exception;
        }
    }

    public static boolean isClarificationQuestion(String message) {
        if (message == null) {
            return false;
        }
        return message.startsWith("Bạn muốn đăng ký tuần nào?")
                || message.startsWith("Bạn muốn đăng ký những ngày nào?")
                || message.startsWith("Bạn muốn đăng ký ca sáng, ca chiều hay cả hai?")
                || message.startsWith("Ngày bạn nói thuộc tháng và năm nào?");
    }

    @Tool(
            name = "clarify_schedule_request",
            description = "Dùng khi yêu cầu đăng ký lịch còn thiếu thông tin bắt buộc. " +
                    "Chỉ truyền các mã còn thiếu: WEEK, DAYS, SHIFT, MONTH_YEAR. Không dùng tool này để lưu lịch."
    )
    public ScheduleAssistantToolResult clarifyScheduleRequest(
            @ToolParam(description = "Các thông tin còn thiếu: WEEK, DAYS, SHIFT, MONTH_YEAR") List<String> missingFields,
            ToolContext toolContext
    ) {
        AssistantToolOutcome outcome = getOutcome(toolContext);
        if (missingFields == null || missingFields.isEmpty()) {
            return record(outcome, ScheduleAssistantToolResult.rejected(
                    "Mình chưa xác định đủ thông tin. Bạn cho mình biết tuần/ngày và ca muốn đăng ký nhé."));
        }

        List<String> questions = new ArrayList<>();
        for (String field : missingFields) {
            if (field == null) {
                return record(outcome, ScheduleAssistantToolResult.rejected(
                        "Mình chưa xác định đủ thông tin. Bạn cho mình biết tuần/ngày và ca muốn đăng ký nhé."));
            }
            switch (field.trim().toUpperCase()) {
                case "WEEK" -> questions.add("Bạn muốn đăng ký tuần nào? Cho mình ngày bắt đầu tuần hoặc ngày, tháng và năm nhé.");
                case "DAYS" -> questions.add("Bạn muốn đăng ký những ngày nào? Ví dụ: từ thứ Hai đến thứ Sáu.");
                case "SHIFT" -> questions.add("Bạn muốn đăng ký ca sáng, ca chiều hay cả hai?");
                case "MONTH_YEAR" -> questions.add("Ngày bạn nói thuộc tháng và năm nào? Ví dụ: 19/10/2026.");
                default -> {
                    return record(outcome, ScheduleAssistantToolResult.rejected(
                            "Mình chưa xác định đủ thông tin. Bạn cho mình biết tuần/ngày và ca muốn đăng ký nhé."));
                }
            }
        }
        String explanation = String.join(" ", questions.stream().distinct().toList());
        return record(outcome, new ScheduleAssistantToolResult("CLARIFY", null, 0, 0, 0, explanation));
    }

    @Tool(
            name = "decline_out_of_scope",
            description = "Dùng khi người dùng yêu cầu nội dung không liên quan trực tiếp đến đăng ký lịch làm."
    )
    public ScheduleAssistantToolResult declineOutOfScope(ToolContext toolContext) {
        return record(getOutcome(toolContext), new ScheduleAssistantToolResult(
                "OUT_OF_SCOPE", null, 0, 0, 0, OUT_OF_SCOPE_MESSAGE));
    }

    @Tool(
            name = "decline_unsupported_schedule_change",
            description = "Dùng khi người dùng yêu cầu xóa, bỏ hoặc thay ca đã đăng ký; hiện chỉ hỗ trợ thêm ca."
    )
    public ScheduleAssistantToolResult declineUnsupportedScheduleChange(ToolContext toolContext) {
        return record(getOutcome(toolContext), new ScheduleAssistantToolResult(
                "REJECTED", null, 0, 0, 0, UNSUPPORTED_CHANGE_MESSAGE));
    }

    private ScheduleAddEntryRequest toScheduleEntry(ScheduleAssistantShiftInput input) {
        if (input == null || input.getWorkDate() == null || input.getShiftCode() == null) {
            throw new DateTimeParseException("Incomplete schedule entry", "", 0);
        }
        ScheduleAddEntryRequest request = new ScheduleAddEntryRequest();
        request.setWorkDate(LocalDate.parse(input.getWorkDate()));
        request.setShiftCode(input.getShiftCode());
        return request;
    }

    private AssistantToolOutcome getOutcome(ToolContext toolContext) {
        Map<String, Object> context = toolContext.getContext();
        Object value = context.get(OUTCOME_CONTEXT_KEY);
        if (value instanceof AssistantToolOutcome outcome) {
            return outcome;
        }
        throw new BusinessException(ErrorCode.AUTH_UNAUTHORIZED);
    }

    private ScheduleAssistantToolResult record(AssistantToolOutcome outcome, ScheduleAssistantToolResult result) {
        outcome.setScheduleResult(result);
        return result;
    }
}
