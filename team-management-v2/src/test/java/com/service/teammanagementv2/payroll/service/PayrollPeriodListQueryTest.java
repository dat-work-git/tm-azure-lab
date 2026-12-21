package com.service.teammanagementv2.payroll.service;

import com.service.teammanagementv2.common.security.UserRole;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PayrollPeriodListQueryTest {

    @Test
    void memberPeriodQuerySeparatesWhereFromUserPredicate() {
        assertTrue(PayrollService.periodListQuery(UserRole.USER)
                .contains(" WHERE i.user_id = ? ORDER BY p.period_start DESC"));
    }

    @Test
    void leaderPeriodQueryKeepsTeamAndPersonalScope() {
        assertTrue(PayrollService.periodListQuery(UserRole.LEADER)
                .contains(" WHERE (i.team_id_snapshot = ? OR i.user_id = ?) ORDER BY p.period_start DESC"));
    }
}
