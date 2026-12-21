package com.service.teammanagementv2.assistant.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ScheduleAssistantShiftInput {

    private String workDate;
    private String shiftCode;
}
