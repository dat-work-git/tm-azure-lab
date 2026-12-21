package com.service.teammanagementv2.schedule.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Getter
@NoArgsConstructor
public class ScheduleEntryRequest {

    @NotNull
    private Long shiftDefinitionId;

    @NotNull
    private LocalDate workDate;

    @Size(max = 500)
    private String note;
}
