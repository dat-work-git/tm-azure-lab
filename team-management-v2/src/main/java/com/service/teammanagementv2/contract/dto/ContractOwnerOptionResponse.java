package com.service.teammanagementv2.contract.dto;

import com.service.teammanagementv2.user.domain.UserAccount;
import lombok.Getter;

@Getter
public class ContractOwnerOptionResponse {

    private final Long id;
    private final String username;
    private final String fullName;
    private final String email;
    private final String avatarUrl;
    private final String role;
    private final Long teamId;

    public ContractOwnerOptionResponse(UserAccount user) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.fullName = user.getFullName();
        this.email = user.getEmail();
        this.avatarUrl = user.getAvatarUrl();
        this.role = user.getRole().name();
        this.teamId = user.getTeam().getId();
    }
}
