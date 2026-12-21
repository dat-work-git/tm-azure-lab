package com.service.teammanagementv2.schedule.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record ScheduleRegistrationWindowResponse(
        LocalDate weekStart,
        LocalDateTime opensAt,
        LocalDateTime closesAt,
        boolean open
) { }
