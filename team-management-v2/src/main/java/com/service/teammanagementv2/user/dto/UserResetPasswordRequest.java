package com.service.teammanagementv2.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UserResetPasswordRequest {

    @NotBlank
    @Size(min = 10, max = 100)
    private String password;

    private Long expectedVersion;
}
