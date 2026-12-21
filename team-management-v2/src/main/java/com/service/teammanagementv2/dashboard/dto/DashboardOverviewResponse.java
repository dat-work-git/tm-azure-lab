package com.service.teammanagementv2.dashboard.dto;

import com.service.teammanagementv2.schedule.dto.ShiftResponse;
import com.service.teammanagementv2.team.dto.TeamResponse;
import com.service.teammanagementv2.user.dto.UserSummaryResponse;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Getter
public class DashboardOverviewResponse {

    private final String periodLabel;
    private final BigDecimal revenue;
    private final BigDecimal previousRevenue;
    private final long contractsInPeriod;
    private final long previousContractsInPeriod;
    private final long activeContracts;
    private final BigDecimal revenueChange;
    private final BigDecimal contractsChange;
    private final int staffScheduled;
    private final int staffTotal;
    private final List<TrendPoint> trend;
    private final List<TodayShift> todayShifts;
    private final List<TeamPerformance> teamPerformance;

    public DashboardOverviewResponse(
            LocalDate from,
            LocalDate to,
            BigDecimal revenue,
            BigDecimal previousRevenue,
            long contractsInPeriod,
            long previousContractsInPeriod,
            long activeContracts,
            BigDecimal revenueChange,
            BigDecimal contractsChange,
            int staffScheduled,
            int staffTotal,
            List<TrendPoint> trend,
            List<TodayShift> todayShifts,
            List<TeamPerformance> teamPerformance
    ) {
        this.periodLabel = String.format("%02d/%02d – %02d/%02d/%04d",
                from.getDayOfMonth(), from.getMonthValue(), to.getDayOfMonth(), to.getMonthValue(), to.getYear());
        this.revenue = revenue;
        this.previousRevenue = previousRevenue;
        this.contractsInPeriod = contractsInPeriod;
        this.previousContractsInPeriod = previousContractsInPeriod;
        this.activeContracts = activeContracts;
        this.revenueChange = revenueChange;
        this.contractsChange = contractsChange;
        this.staffScheduled = staffScheduled;
        this.staffTotal = staffTotal;
        this.trend = trend;
        this.todayShifts = todayShifts;
        this.teamPerformance = teamPerformance;
    }

    @Getter
    public static class TrendPoint {
        private final String label;
        private final BigDecimal value;

        public TrendPoint(LocalDate date, BigDecimal value) {
            this.label = date.getDayOfMonth() + "/" + String.format("%02d", date.getMonthValue());
            this.value = value;
        }
    }

    @Getter
    public static class TodayShift {
        private final ShiftResponse shift;
        private final int scheduled;
        private final int total;
        private final List<UserSummaryResponse> members;

        public TodayShift(ShiftResponse shift, int scheduled, int total, List<UserSummaryResponse> members) {
            this.shift = shift;
            this.scheduled = scheduled;
            this.total = total;
            this.members = members;
        }
    }

    @Getter
    public static class TeamPerformance {
        private final TeamResponse team;
        private final UserSummaryResponse leader;
        private final BigDecimal revenue;
        private final long contracts;
        private final int scheduled;
        private final int total;

        public TeamPerformance(TeamResponse team, UserSummaryResponse leader, BigDecimal revenue, long contracts, int scheduled, int total) {
            this.team = team;
            this.leader = leader;
            this.revenue = revenue;
            this.contracts = contracts;
            this.scheduled = scheduled;
            this.total = total;
        }
    }
}
