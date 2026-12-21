package com.service.teammanagementv2.schedule.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class ScheduleRegistrationWindowPolicyTest {
    private static final LocalDate WEEK_START = LocalDate.of(2026, 9, 21);

    @Test
    void opensAtSundayMidnightVietnamTime() {
        var response = policy("2026-09-19T17:00:00Z").forWeek(WEEK_START);

        assertThat(response.open()).isTrue();
        assertThat(response.opensAt()).isEqualTo(WEEK_START.minusDays(1).atStartOfDay());
        assertThat(response.closesAt()).isEqualTo(WEEK_START.atTime(12, 0));
    }

    @Test
    void remainsOpenThroughNoonMondayAndClosesAfterward() {
        assertThat(policy("2026-09-21T04:59:59Z").forWeek(WEEK_START).open()).isTrue();
        assertThat(policy("2026-09-21T05:00:00Z").forWeek(WEEK_START).open()).isTrue();
        assertThat(policy("2026-09-21T05:00:01Z").forWeek(WEEK_START).open()).isFalse();
    }

    @Test
    void staysClosedBeforeSundayAndForOtherWeeks() {
        assertThat(policy("2026-09-19T16:59:59Z").forWeek(WEEK_START).open()).isFalse();
        assertThat(policy("2026-09-20T03:00:00Z").forWeek(WEEK_START.plusWeeks(1)).open()).isFalse();
    }

    private static ScheduleRegistrationWindowPolicy policy(String now) {
        return new ScheduleRegistrationWindowPolicy(Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
    }
}
