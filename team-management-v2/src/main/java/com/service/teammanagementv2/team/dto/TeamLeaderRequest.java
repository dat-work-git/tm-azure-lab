package com.service.teammanagementv2.team.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class TeamLeaderRequest {

    @NotNull
    private Long userId;

    private Long expectedVersion;
}
