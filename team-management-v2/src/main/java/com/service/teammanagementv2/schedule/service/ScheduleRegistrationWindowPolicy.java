package com.service.teammanagementv2.schedule.service;

import com.service.teammanagementv2.schedule.dto.ScheduleRegistrationWindowResponse;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

@Component
public class ScheduleRegistrationWindowPolicy {
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalTime CLOSE_TIME = LocalTime.NOON;
    private final Clock clock;

    public ScheduleRegistrationWindowPolicy(Clock clock) {
        this.clock = clock;
    }

    public ScheduleRegistrationWindowResponse current() {
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(BUSINESS_ZONE));
        LocalDate weekStart = now.getDayOfWeek() == DayOfWeek.SUNDAY
                ? now.toLocalDate().plusDays(1) : startOfWeekMonday(now.toLocalDate());
        return forWeek(weekStart, now);
    }

    public ScheduleRegistrationWindowResponse forWeek(LocalDate weekStart) {
        return forWeek(weekStart, ZonedDateTime.now(clock.withZone(BUSINESS_ZONE)));
    }

    public void requireOpen(LocalDate weekStart) {
        if (!forWeek(weekStart).open()) {
            throw new com.service.teammanagementv2.common.exception.BusinessException(
                    com.service.teammanagementv2.common.exception.ErrorCode.SCHEDULE_REGISTRATION_CLOSED);
        }
    }

    private ScheduleRegistrationWindowResponse forWeek(LocalDate weekStart, ZonedDateTime now) {
        boolean validWeek = weekStart != null && weekStart.getDayOfWeek() == DayOfWeek.MONDAY;
        LocalDateTime opensAt = validWeek ? weekStart.minusDays(1).atStartOfDay() : null;
        LocalDateTime closesAt = validWeek ? weekStart.atTime(CLOSE_TIME) : null;
        boolean open = validWeek && (
                (now.toLocalDate().equals(weekStart.minusDays(1))
                        && now.getDayOfWeek() == DayOfWeek.SUNDAY)
                        || (now.toLocalDate().equals(weekStart)
                        && now.getDayOfWeek() == DayOfWeek.MONDAY
                        && !now.toLocalTime().isAfter(CLOSE_TIME))
        );
        return new ScheduleRegistrationWindowResponse(weekStart, opensAt, closesAt, open);
    }

    private static LocalDate startOfWeekMonday(LocalDate date) {
        return date.minusDays(date.getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue());
    }
}
