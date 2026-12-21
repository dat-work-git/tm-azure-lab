package com.service.teammanagementv2.schedule.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
public class ScheduleAddEntryRequest {

    private LocalDate workDate;
    private String shiftCode;
}
