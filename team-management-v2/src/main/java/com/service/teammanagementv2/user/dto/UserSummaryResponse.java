package com.service.teammanagementv2.user.dto;

import com.service.teammanagementv2.user.domain.UserAccount;
import lombok.Getter;

/**
 * Non-sensitive user projection for dashboard and schedule views.
 * Email, phone and authentication flags must not be exposed in aggregate endpoints.
 */
@Getter
public class UserSummaryResponse {

    private final Long id;
    private final String username;
    private final String fullName;
    private final String avatarUrl;
    private final String role;
    private final Long teamId;

    public UserSummaryResponse(UserAccount user) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.fullName = user.getFullName();
        this.avatarUrl = user.getAvatarUrl();
        this.role = user.getRole().name();
        this.teamId = user.getTeam() == null ? null : user.getTeam().getId();
    }
}
