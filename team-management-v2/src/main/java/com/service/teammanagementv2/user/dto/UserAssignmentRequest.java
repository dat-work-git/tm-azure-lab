package com.service.teammanagementv2.user.dto;

import com.service.teammanagementv2.common.security.UserRole;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UserAssignmentRequest {

    @NotNull
    private UserRole role;

    private Long teamId;

    private Long expectedVersion;
}
