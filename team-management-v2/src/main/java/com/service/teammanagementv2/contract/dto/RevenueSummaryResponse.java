package com.service.teammanagementv2.contract.dto;

import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
public class RevenueSummaryResponse {

    private final LocalDate periodFrom;
    private final LocalDate periodTo;
    private final long contractCount;
    private final BigDecimal totalRevenue;
    private final BigDecimal leaderShare;

    public RevenueSummaryResponse(
            LocalDate periodFrom,
            LocalDate periodTo,
            long contractCount,
            BigDecimal totalRevenue,
            BigDecimal leaderShare
    ) {
        this.periodFrom = periodFrom;
        this.periodTo = periodTo;
        this.contractCount = contractCount;
        this.totalRevenue = totalRevenue;
        this.leaderShare = leaderShare;
    }
}
