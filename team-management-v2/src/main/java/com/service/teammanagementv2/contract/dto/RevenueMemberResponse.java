package com.service.teammanagementv2.contract.dto;

import lombok.Getter;

import java.math.BigDecimal;

@Getter
public class RevenueMemberResponse {

    private final Long userId;
    private final long contractCount;
    private final BigDecimal revenue;
    private final BigDecimal leaderShare;

    public RevenueMemberResponse(Long userId, long contractCount, BigDecimal revenue, BigDecimal leaderShare) {
        this.userId = userId;
        this.contractCount = contractCount;
        this.revenue = revenue;
        this.leaderShare = leaderShare;
    }
}
