package com.service.teammanagementv2.payroll.service;

import com.service.teammanagementv2.payroll.domain.PayrollPolicy;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PayrollCalculatorTest {
    private final PayrollCalculator calculator = new PayrollCalculator();

    @Test
    void departmentHeadUsesNonCumulativeTiersAtBoundaries() {
        assertHead("0", "2400000.00");
        assertHead("49999999.99", "2400000.00");
        assertHead("50000000", "4800000.00");
        assertHead("60000000", "5760000.00");
        assertHead("99999999.99", "9600000.00");
        assertHead("100000000", "12000000.00");
        assertHead("120000000", "14400000.00");
        assertHead("150000000", "18000000.00");
    }

    @Test
    void leaderGets55PercentOfOwnRevenueAndTwoPercentOfOthersOnlyWhenTeamReachesThreshold() {
        PayrollCalculator.Result eligible = calculator.calculate(PayrollPolicy.LEADER, money("10000000"), 1,
                money("35000000"), money("25000000"), ZERO, null);
        assertEquals(money("5500000"), eligible.personalCommissionAmount);
        assertEquals(money("500000"), eligible.teamBonusAmount);
        assertEquals(money("6000000"), eligible.totalSalary);
        assertEquals(money("0"), calculator.calculate(PayrollPolicy.LEADER, money("30000000"), 1,
                money("30000000"), money("0"), ZERO, null).teamBonusAmount);
        assertEquals(money("0"), calculator.calculate(PayrollPolicy.LEADER, money("10000000"), 1,
                money("29999999.99"), money("19999999.99"), ZERO, null).teamBonusAmount);
    }

    @Test
    void fixedSalaryPenaltyOnlyHalvesBaseAndZeroRevenueStillRetainsConfiguredHalfBase() {
        PayrollCalculator.Result oneDeal = calculator.calculate(PayrollPolicy.BASE_PLUS_30, money("10000000"), 1,
                ZERO, ZERO, ZERO, money("4000000"));
        assertEquals(money("2000000"), oneDeal.baseSalaryApplied);
        assertEquals(money("2000000"), oneDeal.baseSalaryReduction);
        assertEquals(money("3000000"), oneDeal.personalCommissionAmount);
        assertEquals(money("5000000"), oneDeal.totalSalary);

        PayrollCalculator.Result noDeals = calculator.calculate(PayrollPolicy.BASE_PLUS_30, ZERO, 0,
                ZERO, ZERO, ZERO, money("4000000"));
        assertEquals(money("2000000"), noDeals.totalSalary);
    }

    @Test
    void fixedSalaryPlusTwentyFivePercentAppliesTheSameDealPenalty() {
        PayrollCalculator.Result oneDeal = calculator.calculate(PayrollPolicy.BASE_PLUS_25, money("10000000"), 1,
                ZERO, ZERO, ZERO, money("4000000"));
        assertEquals(money("2000000"), oneDeal.baseSalaryApplied);
        assertEquals(money("2000000"), oneDeal.baseSalaryReduction);
        assertEquals(money("2500000"), oneDeal.personalCommissionAmount);
        assertEquals(money("4500000"), oneDeal.totalSalary);

        PayrollCalculator.Result twoDeals = calculator.calculate(PayrollPolicy.BASE_PLUS_25, money("10000000"), 2,
                ZERO, ZERO, ZERO, money("4000000"));
        assertEquals(money("4000000"), twoDeals.baseSalaryApplied);
        assertEquals(money("0"), twoDeals.baseSalaryReduction);
        assertEquals(money("6500000"), twoDeals.totalSalary);
    }

    @Test
    void percentageOnlyPoliciesDoNotApplyTheDealPenalty() {
        PayrollCalculator.Result result = calculator.calculate(PayrollPolicy.PERCENT_50, money("10000000"), 0,
                ZERO, ZERO, ZERO, null);
        assertEquals(money("5000000"), result.totalSalary);
        assertEquals(money("0"), result.baseSalaryReduction);
    }

    @Test
    void basePlusThirtyRequiresExplicitFixedSalaryInput() {
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(PayrollPolicy.BASE_PLUS_30,
                ZERO, 0, ZERO, ZERO, ZERO, null));
    }

    private void assertHead(String departmentRevenue, String expected) {
        PayrollCalculator.Result result = calculator.calculate(PayrollPolicy.DEPARTMENT_HEAD, ZERO, 0,
                ZERO, ZERO, money(departmentRevenue), null);
        assertEquals(money(expected), result.totalSalary, "department revenue=" + departmentRevenue);
    }

    private static BigDecimal money(String value) { return new BigDecimal(value).setScale(2); }
    private static final BigDecimal ZERO = money("0");
}
