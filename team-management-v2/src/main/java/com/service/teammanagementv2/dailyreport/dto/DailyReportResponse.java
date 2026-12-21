package com.service.teammanagementv2.dailyreport.dto;

import com.service.teammanagementv2.dailyreport.domain.DailyReport;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;

@Getter
public class DailyReportResponse {

    private final Long id;
    private final Long userId;
    private final String userFullName;
    private final String userAvatarUrl;
    private final String username;
    private final Long teamId;
    private final String teamName;
    private final LocalDate reportDate;
    private final int spamCount;
    private final int spamCommentCount;
    private final int postCount;
    private final int interactionCount;
    private final int appointmentCount;
    private final int closedCount;
    private final Long version;
    private final Instant createdAt;
    private final Instant updatedAt;

    public DailyReportResponse(DailyReport report) {
        this.id = report.getId();
        this.userId = report.getUser().getId();
        this.userFullName = report.getUser().getFullName();
        this.userAvatarUrl = report.getUser().getAvatarUrl();
        this.username = report.getUser().getUsername();
        this.teamId = report.getTeam().getId();
        this.teamName = report.getTeam().getName();
        this.reportDate = report.getReportDate();
        this.spamCount = report.getSpamCount();
        this.spamCommentCount = report.getSpamCommentCount();
        this.postCount = report.getPostCount();
        this.interactionCount = report.getInteractionCount();
        this.appointmentCount = report.getAppointmentCount();
        this.closedCount = report.getClosedCount();
        this.version = report.getVersion();
        this.createdAt = report.getCreatedAt();
        this.updatedAt = report.getUpdatedAt();
    }
}
