package com.service.teammanagementv2.dailyreport.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class DailyReportWindowPolicyTest {

    private static final ZoneId ZONE = DailyReportWindowPolicy.BUSINESS_ZONE;
    private static final LocalDate REPORT_DATE = LocalDate.of(2026, 10, 30);

    @Test
    void opensAtSixPmVietnamTimeAndClosesAtSixAmNextDay() {
        var policy = policyAt(REPORT_DATE.atTime(18, 0));

        var window = policy.current();

        assertThat(window.getReportDate()).isEqualTo(REPORT_DATE);
        assertThat(window.isCanEdit()).isTrue();
        assertThat(window.getOpensAt()).isEqualTo(at(REPORT_DATE.atTime(18, 0)));
        assertThat(window.getClosesAt()).isEqualTo(at(REPORT_DATE.plusDays(1).atTime(6, 0)));
    }

    @Test
    void doesNotOpenBeforeSixPmOrRemainOpenAtSixAm() {
        assertThat(policyAt(REPORT_DATE.atTime(17, 59)).current().isCanEdit()).isFalse();

        var atClosing = policyAt(REPORT_DATE.plusDays(1).atTime(6, 0));
        assertThat(atClosing.isWindowOpen(REPORT_DATE)).isFalse();
        assertThat(atClosing.current().isCanEdit()).isFalse();
    }

    @Test
    void assignsEarlyMorningSubmissionsToPreviousReportDate() {
        var policy = policyAt(REPORT_DATE.plusDays(1).atTime(5, 59, 59));

        assertThat(policy.current().getReportDate()).isEqualTo(REPORT_DATE);
        assertThat(policy.current().isCanEdit()).isTrue();
        assertThat(policy.isWindowOpen(REPORT_DATE)).isTrue();
    }

    private DailyReportWindowPolicy policyAt(LocalDateTime localTime) {
        return new DailyReportWindowPolicy(Clock.fixed(at(localTime), ZONE));
    }

    private Instant at(LocalDateTime localTime) {
        return localTime.atZone(ZONE).toInstant();
    }
}
