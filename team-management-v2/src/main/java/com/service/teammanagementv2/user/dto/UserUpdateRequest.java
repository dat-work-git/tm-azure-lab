package com.service.teammanagementv2.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UserUpdateRequest {

    @NotBlank
    @Size(max = 150)
    private String fullName;

    @Email
    @Size(max = 255)
    private String email;

    @Size(max = 30)
    private String phone;

    private Long expectedVersion;
}
