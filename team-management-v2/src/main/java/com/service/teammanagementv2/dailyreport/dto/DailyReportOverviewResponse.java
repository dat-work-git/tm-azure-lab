package com.service.teammanagementv2.dailyreport.dto;

import lombok.Getter;

import java.time.LocalDate;

@Getter
public class DailyReportOverviewResponse {

    private final LocalDate reportDate;
    private final Long teamId;
    private final long eligibleCount;
    private final long submittedCount;
    private final long missingCount;
    private final long spamCount;
    private final long spamCommentCount;
    private final long postCount;
    private final long interactionCount;
    private final long appointmentCount;
    private final long closedCount;

    public DailyReportOverviewResponse(LocalDate reportDate, Long teamId, long eligibleCount,
                                       long submittedCount, long spamCount, long spamCommentCount,
                                       long postCount, long interactionCount, long appointmentCount,
                                       long closedCount) {
        this.reportDate = reportDate;
        this.teamId = teamId;
        this.eligibleCount = eligibleCount;
        this.submittedCount = submittedCount;
        this.missingCount = Math.max(eligibleCount - submittedCount, 0);
        this.spamCount = spamCount;
        this.spamCommentCount = spamCommentCount;
        this.postCount = postCount;
        this.interactionCount = interactionCount;
        this.appointmentCount = appointmentCount;
        this.closedCount = closedCount;
    }
}
