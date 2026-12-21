package com.service.teammanagementv2.dailyreport.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DailyReportSaveRequest {

    @NotNull @Min(0)
    private Integer spamCount;

    @NotNull @Min(0)
    private Integer spamCommentCount;

    @NotNull @Min(0)
    private Integer postCount;

    @NotNull @Min(0)
    private Integer interactionCount;

    @NotNull @Min(0)
    private Integer appointmentCount;

    @NotNull @Min(0)
    private Integer closedCount;

    @Min(0)
    private Long expectedVersion;
}
