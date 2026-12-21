package com.service.teammanagementv2.notification.service;

import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.dailyreport.repository.DailyReportRepository;
import com.service.teammanagementv2.dailyreport.service.DailyReportWindowPolicy;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Component
public class DailyReportReminderJob {

    private static final Logger log = LoggerFactory.getLogger(DailyReportReminderJob.class);
    private static final List<UserRole> REPORTING_ROLES = List.of(UserRole.LEADER, UserRole.USER);

    private final UserAccountRepository userRepository;
    private final DailyReportRepository reportRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    public DailyReportReminderJob(UserAccountRepository userRepository, DailyReportRepository reportRepository,
                                  NotificationService notificationService, Clock clock) {
        this.userRepository = userRepository;
        this.reportRepository = reportRepository;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    // Re-run during the 23:00 hour so a restart after 23:00 still catches up; DB uniqueness makes it idempotent.
    @Scheduled(cron = "0 * 23 * * *", zone = "Asia/Ho_Chi_Minh")
    public void remindMissingReports() {
        LocalDate reportDate = LocalDate.now(clock.withZone(DailyReportWindowPolicy.BUSINESS_ZONE));
        userRepository.findEligibleReportUsers(UserStatus.ACTIVE, REPORTING_ROLES, null).forEach(user -> {
            if (reportRepository.existsByUserIdAndReportDate(user.getId(), reportDate)) return;
            try {
                notificationService.createDailyReportReminder(user.getId(), reportDate);
            } catch (RuntimeException exception) {
                // One bad recipient must not prevent reminders for the rest of the team.
                log.warn("Could not create daily report reminder for userId={} date={}", user.getId(), reportDate);
            }
        });
    }
}
