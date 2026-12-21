package com.service.teammanagementv2.payroll.service;

import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;

import java.util.Objects;

/** Pure payroll visibility rules; request filters never replace these server-derived scopes. */
public final class PayrollAccessPolicy {
    private PayrollAccessPolicy() { }

    public static boolean isAdmin(CurrentUser actor) {
        return actor != null && actor.getRole().hasDepartmentAccess();
    }

    public static boolean canSeeDepartmentFinancials(CurrentUser actor) {
        return isAdmin(actor);
    }

    public static boolean canSeeTeamFinancials(CurrentUser actor) {
        return actor != null && actor.getRole() != UserRole.USER;
    }

    public static boolean canReadItem(CurrentUser actor, Long ownerUserId, Long snapshotTeamId) {
        if (actor == null || ownerUserId == null) return false;
        if (isAdmin(actor)) return true;
        if (actor.getRole() == UserRole.LEADER) {
            return Objects.equals(actor.getUserId(), ownerUserId)
                    || actor.getTeamId() != null && Objects.equals(actor.getTeamId(), snapshotTeamId);
        }
        return actor.getRole() == UserRole.USER && Objects.equals(actor.getUserId(), ownerUserId);
    }
}
