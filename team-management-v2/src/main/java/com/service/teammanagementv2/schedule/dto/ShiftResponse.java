package com.service.teammanagementv2.schedule.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.service.teammanagementv2.schedule.repository.ShiftDefinitionTimeView;
import lombok.Getter;

@Getter
public class ShiftResponse {

    private final Long id;
    private final String code;
    private final String name;
    private final String startTime;
    private final String endTime;

    public ShiftResponse(ShiftDefinitionTimeView shift) {
        this(shift.getId(), shift.getCode(), shift.getName(), shift.getStartTime(), shift.getEndTime());
    }

    @JsonCreator
    public ShiftResponse(
            @JsonProperty("id") Long id,
            @JsonProperty("code") String code,
            @JsonProperty("name") String name,
            @JsonProperty("startTime") String startTime,
            @JsonProperty("endTime") String endTime
    ) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.startTime = startTime;
        this.endTime = endTime;
    }
}
