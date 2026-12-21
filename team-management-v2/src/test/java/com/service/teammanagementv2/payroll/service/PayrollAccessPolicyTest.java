package com.service.teammanagementv2.payroll.service;

import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PayrollAccessPolicyTest {
    @Test
    void adminCanReadAnyPayrollItem() {
        assertTrue(PayrollAccessPolicy.canReadItem(user(1, UserRole.ADMIN, null), 99L, 77L));
        assertTrue(PayrollAccessPolicy.canReadItem(user(2, UserRole.SYSTEM_ADMIN, null), 99L, 77L));
    }

    @Test
    void leaderCanReadOwnHistoricalItemAndCurrentTeamButNotAnotherTeam() {
        CurrentUser leader = user(10, UserRole.LEADER, 5L);
        assertTrue(PayrollAccessPolicy.canReadItem(leader, 10L, 8L));
        assertTrue(PayrollAccessPolicy.canReadItem(leader, 11L, 5L));
        assertFalse(PayrollAccessPolicy.canReadItem(leader, 11L, 6L));
    }

    @Test
    void memberCanReadOnlyOwnItem() {
        CurrentUser member = user(20, UserRole.USER, 5L);
        assertTrue(PayrollAccessPolicy.canReadItem(member, 20L, 5L));
        assertFalse(PayrollAccessPolicy.canReadItem(member, 21L, 5L));
        assertFalse(PayrollAccessPolicy.canReadItem(member, 21L, 6L));
    }

    @Test
    void leaderWithoutCurrentTeamFallsBackToOwnItemsOnly() {
        CurrentUser leader = user(10, UserRole.LEADER, null);
        assertTrue(PayrollAccessPolicy.canReadItem(leader, 10L, 5L));
        assertFalse(PayrollAccessPolicy.canReadItem(leader, 11L, 5L));
    }

    @Test
    void memberNeverSeesTeamOrDepartmentAggregatesWhileLeaderOnlySeesTeamAggregates() {
        CurrentUser member = user(20, UserRole.USER, 5L);
        CurrentUser leader = user(10, UserRole.LEADER, 5L);
        CurrentUser admin = user(1, UserRole.ADMIN, null);
        assertFalse(PayrollAccessPolicy.canSeeTeamFinancials(member));
        assertFalse(PayrollAccessPolicy.canSeeDepartmentFinancials(member));
        assertTrue(PayrollAccessPolicy.canSeeTeamFinancials(leader));
        assertFalse(PayrollAccessPolicy.canSeeDepartmentFinancials(leader));
        assertTrue(PayrollAccessPolicy.canSeeDepartmentFinancials(admin));
    }

    private static CurrentUser user(long id, UserRole role, Long teamId) {
        return new CurrentUser(id, "test-" + id, role, teamId);
    }
}
