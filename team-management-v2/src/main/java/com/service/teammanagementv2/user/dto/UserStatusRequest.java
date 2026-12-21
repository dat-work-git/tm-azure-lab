package com.service.teammanagementv2.user.dto;

import com.service.teammanagementv2.user.domain.UserStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UserStatusRequest {

    @NotNull
    private UserStatus status;

    private Long expectedVersion;
}
