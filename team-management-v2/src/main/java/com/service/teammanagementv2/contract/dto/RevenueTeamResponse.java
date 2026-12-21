package com.service.teammanagementv2.contract.dto;

import lombok.Getter;

import java.math.BigDecimal;

@Getter
public class RevenueTeamResponse {

    private final Long teamId;
    private final long contractCount;
    private final BigDecimal revenue;
    private final BigDecimal leaderShare;

    public RevenueTeamResponse(Long teamId, long contractCount, BigDecimal revenue, BigDecimal leaderShare) {
        this.teamId = teamId;
        this.contractCount = contractCount;
        this.revenue = revenue;
        this.leaderShare = leaderShare;
    }
}
