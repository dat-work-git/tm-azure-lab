package com.service.teammanagementv2.common.security;

public enum UserRole {
    SYSTEM_ADMIN,
    DIRECTOR,
    ADMIN,
    LEADER,
    USER;

    public boolean hasDepartmentAccess() {
        return this == SYSTEM_ADMIN || this == DIRECTOR || this == ADMIN;
    }

    public boolean isSystemAdmin() {
        return this == SYSTEM_ADMIN;
    }
}
