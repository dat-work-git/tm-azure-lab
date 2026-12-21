package com.service.teammanagementv2.dailyreport.dto;

import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;

@Getter
public class DailyReportCurrentResponse {

    private final LocalDate reportDate;
    private final Instant serverNow;
    private final Instant opensAt;
    private final Instant closesAt;
    private final boolean canEdit;
    private final DailyReportResponse report;

    public DailyReportCurrentResponse(LocalDate reportDate, Instant serverNow, Instant opensAt,
                                      Instant closesAt, boolean canEdit, DailyReportResponse report) {
        this.reportDate = reportDate;
        this.serverNow = serverNow;
        this.opensAt = opensAt;
        this.closesAt = closesAt;
        this.canEdit = canEdit;
        this.report = report;
    }
}
