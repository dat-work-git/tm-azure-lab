package com.service.teammanagementv2.schedule.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Getter
@NoArgsConstructor
public class ScheduleSubmitRequest {

    private Long expectedVersion;

    private Long userId;

    @NotNull
    private List<@Valid ScheduleEntryRequest> entries = new ArrayList<>();
}
