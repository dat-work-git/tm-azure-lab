package com.service.teammanagementv2.common.security;

import lombok.Getter;

import java.io.Serializable;
import java.security.Principal;
import java.util.Locale;

@Getter
public class CurrentUser implements Principal, Serializable {

    private static final long serialVersionUID = -2337993906735437528L;

    private final Long userId;
    private final String username;
    private final UserRole role;
    private final Long teamId;
    private final long authVersion;
    private final String email;

    public CurrentUser(Long userId, String username, UserRole role, Long teamId) {
        this(userId, username, role, teamId, 0L);
    }

    public CurrentUser(Long userId, String username, UserRole role, Long teamId, long authVersion) {
        this(userId, username, role, teamId, authVersion, null);
    }

    public CurrentUser(Long userId, String username, UserRole role, Long teamId, long authVersion, String email) {
        this.userId = userId;
        this.username = username;
        this.role = role;
        this.teamId = teamId;
        this.authVersion = authVersion;
        this.email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public String getName() {
        return username;
    }
}
