package com.service.teammanagementv2.dashboard.dto;

import com.service.teammanagementv2.user.dto.UserSummaryResponse;
import lombok.Getter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Getter
public class TeamRevenueResponse {
    private final LocalDate periodStart;
    private final LocalDate periodEndExclusive;
    private final long totalContracts;
    private final String totalRevenue;
    private final List<TeamRow> teams;

    public TeamRevenueResponse(LocalDate start, LocalDate end, long totalContracts, BigDecimal totalRevenue, List<TeamRow> teams) {
        this.periodStart = start;
        this.periodEndExclusive = end;
        this.totalContracts = totalContracts;
        this.totalRevenue = money(totalRevenue);
        this.teams = teams;
    }

    @Getter
    public static class TeamRow {
        private final Long teamId;
        private final String teamName;
        private final String teamStatus;
        private final UserSummaryResponse leader;
        private final long contractCount;
        private final String revenue;

        public TeamRow(Long teamId, String name, String status, UserSummaryResponse leader, long count, BigDecimal revenue) {
            this.teamId = teamId; this.teamName = name; this.teamStatus = status;
            this.leader = leader; this.contractCount = count; this.revenue = money(revenue);
        }
    }

    @Getter
    public static class MemberRow {
        private final Long userId;
        private final String fullName;
        private final long contractCount;
        private final String revenue;

        public MemberRow(Long userId, String name, long count, BigDecimal revenue) {
            this.userId = userId; this.fullName = name; this.contractCount = count; this.revenue = money(revenue);
        }
    }

    @Getter
    public static class Details {
        private final LocalDate periodStart;
        private final LocalDate periodEndExclusive;
        private final TeamRow team;
        private final List<MemberRow> members;

        public Details(LocalDate start, LocalDate end, TeamRow team, List<MemberRow> members) {
            this.periodStart = start; this.periodEndExclusive = end; this.team = team; this.members = members;
        }
    }

    private static String money(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP).toPlainString(); }
}
