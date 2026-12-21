package com.service.teammanagementv2.dailyreport.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

@Component
public class DailyReportWindowPolicy {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalTime OPENS_AT = LocalTime.of(18, 0);
    private static final LocalTime CLOSES_AT = LocalTime.of(6, 0);

    private final Clock clock;

    public DailyReportWindowPolicy(Clock clock) {
        this.clock = clock;
    }

    public Window current() {
        Instant now = clock.instant();
        LocalDateTime localNow = LocalDateTime.ofInstant(now, BUSINESS_ZONE);
        LocalDate reportDate = localNow.getHour() < CLOSES_AT.getHour()
                ? localNow.toLocalDate().minusDays(1)
                : localNow.toLocalDate();
        LocalDateTime opensAt = LocalDateTime.of(reportDate, OPENS_AT);
        LocalDateTime closesAt = LocalDateTime.of(reportDate.plusDays(1), CLOSES_AT);
        boolean canEdit = !localNow.isBefore(opensAt) && localNow.isBefore(closesAt);
        return new Window(reportDate, now, opensAt.atZone(BUSINESS_ZONE).toInstant(),
                closesAt.atZone(BUSINESS_ZONE).toInstant(), canEdit);
    }

    public LocalDate businessDate() {
        return current().getReportDate();
    }

    public boolean isWindowOpen(LocalDate reportDate) {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), BUSINESS_ZONE);
        LocalDateTime opensAt = LocalDateTime.of(reportDate, OPENS_AT);
        LocalDateTime closesAt = LocalDateTime.of(reportDate.plusDays(1), CLOSES_AT);
        return !now.isBefore(opensAt) && now.isBefore(closesAt);
    }

    public static class Window {
        private final LocalDate reportDate;
        private final Instant serverNow;
        private final Instant opensAt;
        private final Instant closesAt;
        private final boolean canEdit;

        public Window(LocalDate reportDate, Instant serverNow, Instant opensAt, Instant closesAt, boolean canEdit) {
            this.reportDate = reportDate;
            this.serverNow = serverNow;
            this.opensAt = opensAt;
            this.closesAt = closesAt;
            this.canEdit = canEdit;
        }

        public LocalDate getReportDate() { return reportDate; }
        public Instant getServerNow() { return serverNow; }
        public Instant getOpensAt() { return opensAt; }
        public Instant getClosesAt() { return closesAt; }
        public boolean isCanEdit() { return canEdit; }
    }
}
