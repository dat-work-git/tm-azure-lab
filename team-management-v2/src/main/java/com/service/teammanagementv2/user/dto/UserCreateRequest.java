package com.service.teammanagementv2.user.dto;

import com.service.teammanagementv2.common.security.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class UserCreateRequest {

    @NotBlank
    @Size(max = 80)
    private String username;

    @NotBlank
    @Size(min = 10, max = 128)
    private String password;

    @NotBlank
    @Size(max = 150)
    private String fullName;

    @Email
    @Size(max = 255)
    private String email;

    @Size(max = 30)
    private String phone;

    @NotNull
    private UserRole role;

    private Long teamId;
}
