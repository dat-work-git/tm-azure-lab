package com.service.teammanagementv2.dailyreport.dto;

import com.service.teammanagementv2.dailyreport.domain.DailyReport;
import com.service.teammanagementv2.user.domain.UserAccount;
import lombok.Getter;

import java.time.Instant;

@Getter
public class DailyReportSubmissionResponse {

    private final Long userId;
    private final String fullName;
    private final String avatarUrl;
    private final String username;
    private final Long teamId;
    private final String teamName;
    private final boolean submitted;
    private final Instant submittedAt;
    private final Long reportId;

    public DailyReportSubmissionResponse(UserAccount user, DailyReport report) {
        this.userId = user.getId();
        this.fullName = user.getFullName();
        this.avatarUrl = user.getAvatarUrl();
        this.username = user.getUsername();
        this.teamId = user.getTeam().getId();
        this.teamName = user.getTeam().getName();
        this.submitted = report != null;
        this.submittedAt = report == null ? null : report.getCreatedAt();
        this.reportId = report == null ? null : report.getId();
    }
}
