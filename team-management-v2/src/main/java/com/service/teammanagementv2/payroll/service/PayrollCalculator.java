package com.service.teammanagementv2.payroll.service;

import com.service.teammanagementv2.payroll.domain.PayrollPolicy;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component
public class PayrollCalculator {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal TWO = new BigDecimal("2");
    private static final BigDecimal MILLION = new BigDecimal("1000000");

    public Result calculate(PayrollPolicy policy, BigDecimal personalRevenue, long deals,
                            BigDecimal teamRevenue, BigDecimal teamOtherRevenue,
                            BigDecimal departmentRevenue, BigDecimal baseSalaryInput) {
        BigDecimal personal = money(personalRevenue);
        BigDecimal team = money(teamRevenue);
        BigDecimal others = money(teamOtherRevenue);
        BigDecimal department = money(departmentRevenue);
        BigDecimal baseInput = baseSalaryInput == null ? ZERO : money(baseSalaryInput);
        BigDecimal baseApplied = ZERO;
        BigDecimal baseReduction = ZERO;
        BigDecimal personalRate = ZERO;
        BigDecimal personalCommission = ZERO;
        BigDecimal teamRate = ZERO;
        BigDecimal teamBonus = ZERO;
        boolean teamEligible = false;
        String headTier = null;
        BigDecimal headCommissionRate = ZERO;
        BigDecimal headCommission = ZERO;
        BigDecimal headBasis = null;
        BigDecimal total;

        switch (policy) {
            case DEPARTMENT_HEAD -> {
                headBasis = department;
                if (department.compareTo(new BigDecimal("50000000")) < 0) {
                    headTier = "UNDER_50M";
                    baseApplied = new BigDecimal("2400000.00");
                } else if (department.compareTo(new BigDecimal("100000000")) < 0) {
                    headTier = "FROM_50M_TO_UNDER_100M";
                    baseApplied = new BigDecimal("4800000.00");
                    headCommissionRate = new BigDecimal("0.09600");
                    headCommission = percent(department.subtract(new BigDecimal("50000000")), headCommissionRate);
                } else {
                    headTier = "FROM_100M";
                    baseApplied = new BigDecimal("12000000.00");
                    headCommissionRate = new BigDecimal("0.12000");
                    headCommission = percent(department.subtract(new BigDecimal("100000000")), headCommissionRate);
                }
                total = baseApplied.add(headCommission);
            }
            case LEADER -> {
                personalRate = new BigDecimal("0.55000");
                personalCommission = percent(personal, personalRate);
                teamEligible = team.compareTo(new BigDecimal("30000000")) >= 0;
                if (teamEligible) {
                    teamRate = new BigDecimal("0.02000");
                    teamBonus = percent(others, teamRate);
                }
                total = personalCommission.add(teamBonus);
            }
            case PERCENT_60, PERCENT_50, PERCENT_45 -> {
                personalRate = switch (policy) {
                    case PERCENT_60 -> new BigDecimal("0.60000");
                    case PERCENT_50 -> new BigDecimal("0.50000");
                    default -> new BigDecimal("0.45000");
                };
                personalCommission = percent(personal, personalRate);
                total = personalCommission;
            }
            case BASE_PLUS_30, BASE_PLUS_25 -> {
                if (baseSalaryInput == null) throw new IllegalArgumentException(policy + " requires baseSalaryInput");
                baseApplied = deals >= 2 ? baseInput : baseInput.divide(TWO, 2, RoundingMode.HALF_UP);
                baseReduction = baseInput.subtract(baseApplied);
                personalRate = policy == PayrollPolicy.BASE_PLUS_30
                        ? new BigDecimal("0.30000") : new BigDecimal("0.25000");
                personalCommission = percent(personal, personalRate);
                total = baseApplied.add(personalCommission);
            }
            default -> throw new IllegalArgumentException("Unsupported payroll policy");
        }
        return new Result(money(personal), deals, team, others, department, baseInput, money(baseApplied),
                money(baseReduction), personalRate, money(personalCommission), teamRate, money(teamBonus),
                teamEligible, headTier, headBasis == null ? null : money(headBasis), headCommissionRate,
                money(headCommission), money(total));
    }

    private static BigDecimal percent(BigDecimal amount, BigDecimal rate) {
        return money(amount.multiply(rate));
    }

    private static BigDecimal money(BigDecimal value) {
        if (value == null) return ZERO;
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    public static final class Result {
        public final BigDecimal personalRevenue;
        public final long personalDealCount;
        public final BigDecimal teamRevenue;
        public final BigDecimal teamOtherRevenue;
        public final BigDecimal departmentRevenue;
        public final BigDecimal baseSalaryInput;
        public final BigDecimal baseSalaryApplied;
        public final BigDecimal baseSalaryReduction;
        public final BigDecimal personalCommissionRate;
        public final BigDecimal personalCommissionAmount;
        public final BigDecimal teamBonusRate;
        public final BigDecimal teamBonusAmount;
        public final boolean teamBonusEligible;
        public final String headTier;
        public final BigDecimal headRevenueBasis;
        public final BigDecimal headCommissionRate;
        public final BigDecimal headCommissionAmount;
        public final BigDecimal totalSalary;

        private Result(BigDecimal personalRevenue, long personalDealCount, BigDecimal teamRevenue,
                       BigDecimal teamOtherRevenue, BigDecimal departmentRevenue, BigDecimal baseSalaryInput,
                       BigDecimal baseSalaryApplied, BigDecimal baseSalaryReduction,
                       BigDecimal personalCommissionRate, BigDecimal personalCommissionAmount,
                       BigDecimal teamBonusRate, BigDecimal teamBonusAmount, boolean teamBonusEligible,
                       String headTier, BigDecimal headRevenueBasis, BigDecimal headCommissionRate,
                       BigDecimal headCommissionAmount, BigDecimal totalSalary) {
            this.personalRevenue = personalRevenue;
            this.personalDealCount = personalDealCount;
            this.teamRevenue = teamRevenue;
            this.teamOtherRevenue = teamOtherRevenue;
            this.departmentRevenue = departmentRevenue;
            this.baseSalaryInput = baseSalaryInput;
            this.baseSalaryApplied = baseSalaryApplied;
            this.baseSalaryReduction = baseSalaryReduction;
            this.personalCommissionRate = personalCommissionRate;
            this.personalCommissionAmount = personalCommissionAmount;
            this.teamBonusRate = teamBonusRate;
            this.teamBonusAmount = teamBonusAmount;
            this.teamBonusEligible = teamBonusEligible;
            this.headTier = headTier;
            this.headRevenueBasis = headRevenueBasis;
            this.headCommissionRate = headCommissionRate;
            this.headCommissionAmount = headCommissionAmount;
            this.totalSalary = totalSalary;
        }
    }
}
