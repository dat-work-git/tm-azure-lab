package com.service.teammanagementv2.contract.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RevenueCalculatorTest {

    private final RevenueCalculator calculator = new RevenueCalculator();

    @Test
    void calculatesRevenueAndLeaderShareFromCommission() {
        RevenueCalculator.Breakdown result = calculator.calculate(
                new BigDecimal("10000000"),
                new BigDecimal("10"),
                new BigDecimal("50000")
        );

        assertThat(result.revenue()).isEqualByComparingTo("950000");
        assertThat(result.leaderShare()).isEqualByComparingTo("47500");
    }

    @Test
    void calculatesTheAgreedRoomCommissionDiscountExample() {
        RevenueCalculator.Breakdown result = calculator.calculate(
                new BigDecimal("5000000"),
                new BigDecimal("80"),
                new BigDecimal("1000000")
        );

        assertThat(result.revenue()).isEqualByComparingTo("3000000.00");
    }

    @Test
    void doesNotReturnNegativeRevenue() {
        RevenueCalculator.Breakdown result = calculator.calculate(
                new BigDecimal("1000000"),
                new BigDecimal("5"),
                new BigDecimal("1000000")
        );

        assertThat(result.revenue()).isEqualByComparingTo("0");
        assertThat(result.leaderShare()).isEqualByComparingTo("0");
    }

    @Test
    void excludesLeaderOwnContractFromLeaderShare() {
        RevenueCalculator.Breakdown result = calculator.calculate(
                new BigDecimal("10000000"),
                new BigDecimal("10"),
                BigDecimal.ZERO,
                false
        );

        assertThat(result.revenue()).isEqualByComparingTo("1000000");
        assertThat(result.leaderShare()).isEqualByComparingTo("0");
    }
}
