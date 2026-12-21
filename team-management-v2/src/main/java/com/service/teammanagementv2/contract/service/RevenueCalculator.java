package com.service.teammanagementv2.contract.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

@Component
public class RevenueCalculator {

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal LEADER_RATE = BigDecimal.valueOf(5);

    public Breakdown calculate(BigDecimal roomPrice, BigDecimal commission, BigDecimal discountAmount) {
        return calculate(roomPrice, commission, discountAmount, true);
    }

    public Breakdown calculate(
            BigDecimal roomPrice,
            BigDecimal commission,
            BigDecimal discountAmount,
            boolean includeLeaderShare
    ) {
        BigDecimal commissionAmount = roomPrice
                .multiply(commission)
                .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal revenue = commissionAmount.subtract(discountAmount).max(BigDecimal.ZERO);
        BigDecimal leaderShare = revenue
                .multiply(LEADER_RATE)
                .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        if (!includeLeaderShare) {
            leaderShare = BigDecimal.ZERO.setScale(2);
        }
        return new Breakdown(revenue, leaderShare);
    }

    public static final class Breakdown {

        private final BigDecimal revenue;
        private final BigDecimal leaderShare;

        public Breakdown(BigDecimal revenue, BigDecimal leaderShare) {
            this.revenue = revenue;
            this.leaderShare = leaderShare;
        }

        public BigDecimal revenue() {
            return revenue;
        }

        public BigDecimal leaderShare() {
            return leaderShare;
        }
    }
}
