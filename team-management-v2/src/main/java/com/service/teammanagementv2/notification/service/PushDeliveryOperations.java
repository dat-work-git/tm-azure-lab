package com.service.teammanagementv2.notification.service;

import com.service.teammanagementv2.dailyreport.repository.DailyReportRepository;
import com.service.teammanagementv2.notification.domain.NotificationPushDelivery;
import com.service.teammanagementv2.notification.domain.NotificationSetting;
import com.service.teammanagementv2.notification.repository.NotificationPushDeliveryRepository;
import com.service.teammanagementv2.notification.repository.NotificationSettingRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.common.security.UserRole;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class PushDeliveryOperations {

    private static final int MAX_ATTEMPTS = 5;
    private final NotificationPushDeliveryRepository deliveryRepository;
    private final NotificationSettingRepository settingRepository;
    private final UserAccountRepository userRepository;
    private final DailyReportRepository reportRepository;
    private final Clock clock;

    public PushDeliveryOperations(NotificationPushDeliveryRepository deliveryRepository,
                                  NotificationSettingRepository settingRepository,
                                  UserAccountRepository userRepository,
                                  DailyReportRepository reportRepository, Clock clock) {
        this.deliveryRepository = deliveryRepository;
        this.settingRepository = settingRepository;
        this.userRepository = userRepository;
        this.reportRepository = reportRepository;
        this.clock = clock;
    }

    @Transactional
    public List<Long> claimBatch() {
        Instant now = clock.instant();
        return deliveryRepository.lockNextBatch(now, PageRequest.of(0, 50)).stream().map(delivery -> {
            delivery.claim(now.plus(Duration.ofMinutes(2)));
            return delivery.getId();
        }).toList();
    }

    @Transactional
    public PushPayload prepare(Long id) {
        NotificationPushDelivery delivery = deliveryRepository.findById(id).orElse(null);
        if (delivery == null || !"SENDING".equals(delivery.getStatus())) return null;
        var notification = delivery.getNotification();
        var device = delivery.getDevice();
        Instant now = clock.instant();
        Long recipientId = notification.getRecipientUserId();
        var user = userRepository.findByIdWithTeam(recipientId).orElse(null);
        boolean invalid = notification.getResolvedAt() != null || device.getDisabledAt() != null
                || !device.getExpiresAt().isAfter(now) || !device.getUserId().equals(recipientId)
                || user == null || user.getStatus() != UserStatus.ACTIVE || user.getTeam() == null
                || !"ACTIVE".equals(user.getTeam().getStatus())
                || (user.getRole() != UserRole.USER && user.getRole() != UserRole.LEADER)
                || !user.isPushNotificationsEnabled()
                || !settingRepository.findById(1L).map(NotificationSetting::isGlobalPushEnabled).orElse(true);
        if (!invalid && NotificationService.DAILY_REPORT_REMINDER.equals(notification.getType())) {
            invalid = notification.getReferenceDate() == null
                    || reportRepository.existsByUserIdAndReportDate(recipientId, notification.getReferenceDate());
        }
        if (invalid) {
            delivery.skipped();
            return null;
        }
        return new PushPayload(device.getFcmToken(), notification.getTitle(), notification.getBody(), notification.getTargetPath());
    }

    @Transactional
    public void sent(Long id) {
        deliveryRepository.findById(id).ifPresent(delivery -> delivery.sent(clock.instant()));
    }

    @Transactional
    public void failed(Long id, PushSendException exception) {
        deliveryRepository.findById(id).ifPresent(delivery -> {
            if (exception.isInvalidToken()) delivery.getDevice().disable(clock.instant());
            boolean retryable = exception.isRetryable() && delivery.getAttempts() < MAX_ATTEMPTS;
            long seconds = Math.min(3600, 30L * (1L << Math.min(delivery.getAttempts(), 7)));
            delivery.failed(exception.getCode(), clock.instant().plusSeconds(seconds), retryable);
        });
    }

    public static class PushPayload {
        private final String token;
        private final String title;
        private final String body;
        private final String targetPath;

        public PushPayload(String token, String title, String body, String targetPath) {
            this.token = token;
            this.title = title;
            this.body = body;
            this.targetPath = targetPath;
        }

        public String getToken() { return token; }
        public String getTitle() { return title; }
        public String getBody() { return body; }
        public String getTargetPath() { return targetPath; }
    }
}
