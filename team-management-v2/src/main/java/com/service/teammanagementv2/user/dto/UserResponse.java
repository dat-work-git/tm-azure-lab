package com.service.teammanagementv2.user.dto;

import com.service.teammanagementv2.user.domain.UserAccount;
import lombok.Getter;

@Getter
public class UserResponse {

    private final Long id;
    private final String username;
    private final String fullName;
    private final String email;
    private final String phone;
    private final String avatarUrl;
    private final String role;
    private final Long teamId;
    private final String status;
    private final boolean mustChangePassword;
    private final Long version;

    public UserResponse(UserAccount user) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.fullName = user.getFullName();
        this.email = user.getEmail();
        this.phone = user.getPhone();
        this.avatarUrl = user.getAvatarUrl();
        this.role = user.getRole().name();
        this.teamId = user.getTeam() == null ? null : user.getTeam().getId();
        this.status = user.getStatus().name();
        this.mustChangePassword = false;
        this.version = user.getVersion();
    }
}
