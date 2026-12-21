package com.service.teammanagementv2.team.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class TeamStatusRequest {

    @NotBlank
    private String status;

    private Long expectedVersion;
}
