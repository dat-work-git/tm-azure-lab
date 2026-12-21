package com.service.teammanagementv2.schedule.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ScheduleEntryOffRequest {

    @NotNull
    private Boolean off;

    @NotNull
    private Long expectedVersion;
}
