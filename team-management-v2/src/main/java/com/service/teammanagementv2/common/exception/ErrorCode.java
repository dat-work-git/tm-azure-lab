package com.service.teammanagementv2.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    AUTH_UNAUTHORIZED("ERROR.AUTH.UNAUTHORIZED", "Unauthorized", HttpStatus.UNAUTHORIZED),
    AUTH_BAD_CREDENTIALS("ERROR.AUTH.BAD_CREDENTIALS", "Tên đăng nhập hoặc mật khẩu không đúng", HttpStatus.UNAUTHORIZED),
    AUTH_FORBIDDEN("ERROR.AUTH.FORBIDDEN", "Truy cập bị từ chối", HttpStatus.FORBIDDEN),
    AUTH_ACCOUNT_LOCKED("ERROR.AUTH.ACCOUNT_LOCKED", "Tài khoản đã bị khóa", HttpStatus.FORBIDDEN),
    AUTH_ACCOUNT_INACTIVE("ERROR.AUTH.ACCOUNT_INACTIVE", "Tài khoản chưa được kích hoạt", HttpStatus.FORBIDDEN),
    AUTH_CSRF_INVALID("ERROR.AUTH.CSRF_INVALID", "CSRF token không hợp lệ", HttpStatus.FORBIDDEN),
    AUTH_SESSION_EXPIRED("ERROR.AUTH.SESSION_EXPIRED", "Phiên làm việc đã hết hạn", HttpStatus.UNAUTHORIZED),
    AUTH_RATE_LIMITED("ERROR.AUTH.RATE_LIMITED", "Bạn thử đăng nhập quá nhiều lần, vui lòng thử lại sau", HttpStatus.TOO_MANY_REQUESTS),
    AUTH_CURRENT_PASSWORD_INVALID("ERROR.AUTH.CURRENT_PASSWORD_INVALID", "Mật khẩu hiện tại không đúng", HttpStatus.BAD_REQUEST),

    SESSION_STORE_UNAVAILABLE("ERROR.SESSION.STORE_UNAVAILABLE", "Dịch vụ phiên làm việc tạm thời không khả dụng", HttpStatus.SERVICE_UNAVAILABLE),

    VALIDATION("ERROR.VALIDATION", "Dữ liệu đầu vào không hợp lệ", HttpStatus.BAD_REQUEST),
    REQUEST_BAD_FORMAT("ERROR.REQUEST.BAD_FORMAT", "Định dạng request không hợp lệ", HttpStatus.BAD_REQUEST),
    REQUEST_MISSING_PARAMETER("ERROR.REQUEST.MISSING_PARAMETER", "Thiếu tham số bắt buộc", HttpStatus.BAD_REQUEST),

    USER_NOT_FOUND("ERROR.USER.NOT_FOUND", "Người dùng không tồn tại", HttpStatus.NOT_FOUND),
    USER_USERNAME_EXISTS("ERROR.USER.USERNAME_EXISTS", "Tên đăng nhập đã tồn tại", HttpStatus.CONFLICT),
    USER_EMAIL_EXISTS("ERROR.USER.EMAIL_EXISTS", "Email đã tồn tại", HttpStatus.CONFLICT),
    USER_LAST_SYSTEM_ADMIN("ERROR.USER.LAST_SYSTEM_ADMIN", "Không thể vô hiệu hóa hoặc hạ quyền SYSTEM_ADMIN cuối cùng", HttpStatus.CONFLICT),
    USER_AVATAR_INVALID("ERROR.USER.AVATAR_INVALID", "Ảnh đại diện không hợp lệ. Hãy chọn ảnh JPEG hoặc PNG", HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    USER_AVATAR_TOO_LARGE("ERROR.USER.AVATAR_TOO_LARGE", "Ảnh đại diện tối đa 5 MB và 12 megapixel", HttpStatus.PAYLOAD_TOO_LARGE),
    USER_AVATAR_STORAGE_UNAVAILABLE("ERROR.USER.AVATAR_STORAGE_UNAVAILABLE", "Không thể lưu ảnh đại diện lúc này", HttpStatus.SERVICE_UNAVAILABLE),

    TEAM_NOT_FOUND("ERROR.TEAM.NOT_FOUND", "Team không tồn tại", HttpStatus.NOT_FOUND),
    TEAM_CODE_EXISTS("ERROR.TEAM.CODE_EXISTS", "Mã team đã tồn tại", HttpStatus.CONFLICT),
    TEAM_LEADER_ALREADY_ASSIGNED("ERROR.TEAM.LEADER_ALREADY_ASSIGNED", "Team đã có leader đang hoạt động", HttpStatus.CONFLICT),

    CONTRACT_NOT_FOUND("ERROR.CONTRACT.NOT_FOUND", "Hợp đồng không tồn tại", HttpStatus.NOT_FOUND),
    CONTRACT_OWNER_NOT_ELIGIBLE("ERROR.CONTRACT.OWNER_NOT_ELIGIBLE", "Người sở hữu phải là nhân viên, trưởng nhóm hoặc Admin đang được gán làm trưởng nhóm", HttpStatus.BAD_REQUEST),
    CONTRACT_INVALID_COMMISSION("ERROR.CONTRACT.INVALID_COMMISSION", "Hoa hồng phải nằm trong khoảng từ 0 đến 100", HttpStatus.BAD_REQUEST),
    CONTRACT_INVALID_DISCOUNT("ERROR.CONTRACT.INVALID_DISCOUNT", "Chiết khấu phải là số tiền không âm", HttpStatus.BAD_REQUEST),
    CONTRACT_INVALID_MONTH_DEPOSIT("ERROR.CONTRACT.INVALID_MONTH_DEPOSIT", "Vui lòng chọn cọc 1 tháng hoặc 1,5 tháng", HttpStatus.BAD_REQUEST),
    CONTRACT_ROLE_SNAPSHOT_MISSING("ERROR.CONTRACT.ROLE_SNAPSHOT_MISSING", "Hợp đồng chưa có vai trò tại thời điểm chốt", HttpStatus.CONFLICT),
    CONTRACT_OWNER_LOCKED_AFTER_CLOSE("ERROR.CONTRACT.OWNER_LOCKED_AFTER_CLOSE", "Không thể đổi người sở hữu sau khi hợp đồng đã chốt", HttpStatus.CONFLICT),

    DATA_STALE_VERSION("ERROR.DATA.STALE_VERSION", "Dữ liệu đã thay đổi. Vui lòng tải lại trước khi lưu", HttpStatus.CONFLICT),
    DATA_CONFLICT("ERROR.DATA.CONFLICT", "Dữ liệu đang bị xung đột, vui lòng kiểm tra lại", HttpStatus.CONFLICT),

    SCHEDULE_INVALID_WEEK("ERROR.SCHEDULE.INVALID_WEEK", "Ngày bắt đầu tuần phải là thứ Hai", HttpStatus.BAD_REQUEST),
    SCHEDULE_DATE_OUT_OF_WEEK("ERROR.SCHEDULE.DATE_OUT_OF_WEEK", "Ngày làm việc không thuộc tuần đã chọn", HttpStatus.BAD_REQUEST),
    SCHEDULE_ENTRY_NOT_FOUND("ERROR.SCHEDULE.ENTRY_NOT_FOUND", "Ca làm không tồn tại", HttpStatus.NOT_FOUND),
    SCHEDULE_REGISTRATION_CLOSED("ERROR.SCHEDULE.REGISTRATION_CLOSED", "Đã hết thời gian đăng ký lịch làm cho tuần này", HttpStatus.CONFLICT),
    SCHEDULE_EXPORT_LIMIT("ERROR.SCHEDULE.EXPORT_LIMIT", "Lịch xuất vượt giới hạn cho phép", HttpStatus.BAD_REQUEST),

    ASSISTANT_UNAVAILABLE("ERROR.ASSISTANT.UNAVAILABLE", "Trợ lý hiện chưa khả dụng, vui lòng thử lại sau", HttpStatus.SERVICE_UNAVAILABLE),

    REPORT_WINDOW_CLOSED("ERROR.REPORT.WINDOW_CLOSED", "Đã hết thời gian gửi hoặc chỉnh sửa báo cáo ngày", HttpStatus.CONFLICT),
    REPORT_NOT_FOUND("ERROR.REPORT.NOT_FOUND", "Báo cáo ngày không tồn tại", HttpStatus.NOT_FOUND),
    REPORT_NOT_ELIGIBLE("ERROR.REPORT.NOT_ELIGIBLE", "Tài khoản không thuộc diện gửi báo cáo ngày", HttpStatus.FORBIDDEN),
    REPORT_EXPORT_LIMIT("ERROR.REPORT.EXPORT_LIMIT", "Khoảng xuất báo cáo quá lớn, vui lòng thu hẹp bộ lọc", HttpStatus.BAD_REQUEST),
    NOTIFICATION_NOT_FOUND("ERROR.NOTIFICATION.NOT_FOUND", "Thông báo không tồn tại", HttpStatus.NOT_FOUND),
    NOTIFICATION_DEVICE_INVALID("ERROR.NOTIFICATION.DEVICE_INVALID", "Thiết bị thông báo không hợp lệ", HttpStatus.BAD_REQUEST),

    PAYROLL_PERIOD_INVALID("ERROR.PAYROLL.PERIOD_INVALID", "Kỳ lương phải bắt đầu vào ngày 6", HttpStatus.BAD_REQUEST),
    PAYROLL_PERIOD_EXISTS("ERROR.PAYROLL.PERIOD_EXISTS", "Kỳ lương này đã tồn tại", HttpStatus.CONFLICT),
    PAYROLL_PERIOD_NOT_FOUND("ERROR.PAYROLL.PERIOD_NOT_FOUND", "Kỳ lương không tồn tại", HttpStatus.NOT_FOUND),
    PAYROLL_ITEM_NOT_FOUND("ERROR.PAYROLL.ITEM_NOT_FOUND", "Phiếu lương không tồn tại", HttpStatus.NOT_FOUND),
    PAYROLL_RUN_NOT_FOUND("ERROR.PAYROLL.RUN_NOT_FOUND", "Lần tính lương không tồn tại", HttpStatus.NOT_FOUND),
    PAYROLL_CONFIG_INCOMPLETE("ERROR.PAYROLL.CONFIG_INCOMPLETE", "Cấu hình kỳ lương chưa đầy đủ hoặc còn nhân sự chưa được xử lý", HttpStatus.CONFLICT),
    PAYROLL_POLICY_INVALID("ERROR.PAYROLL.POLICY_INVALID", "Chính sách lương không phù hợp với vai trò hoặc dữ liệu đầu vào", HttpStatus.BAD_REQUEST),
    PAYROLL_ASSIGNMENT_AMBIGUOUS("ERROR.PAYROLL.ASSIGNMENT_AMBIGUOUS", "Nhân sự đổi vai trò hoặc team trong kỳ; cần quản trị viên xử lý cấu hình trước khi tính", HttpStatus.CONFLICT),
    PAYROLL_NOT_CALCULATED("ERROR.PAYROLL.NOT_CALCULATED", "Kỳ lương chưa được tính", HttpStatus.CONFLICT),
    PAYROLL_EXPORT_LIMIT("ERROR.PAYROLL.EXPORT_LIMIT", "Số dòng xuất vượt giới hạn cho phép", HttpStatus.BAD_REQUEST),

    SYSTEM_INTERNAL("ERROR.SYSTEM.INTERNAL", "Lỗi hệ thống", HttpStatus.INTERNAL_SERVER_ERROR);

    private final String code;
    private final String defaultMessage;
    private final HttpStatus httpStatus;
}
