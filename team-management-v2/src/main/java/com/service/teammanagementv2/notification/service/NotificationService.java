package com.service.teammanagementv2.notification.service;

import com.service.teammanagementv2.common.api.PageResponse;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.config.PushProperties;
import com.service.teammanagementv2.config.SessionLifetimeProperties;
import com.service.teammanagementv2.dailyreport.repository.DailyReportRepository;
import com.service.teammanagementv2.notification.domain.Notification;
import com.service.teammanagementv2.notification.domain.NotificationDevice;
import com.service.teammanagementv2.notification.domain.NotificationPushDelivery;
import com.service.teammanagementv2.notification.domain.NotificationSetting;
import com.service.teammanagementv2.notification.dto.NotificationDeviceRequest;
import com.service.teammanagementv2.notification.dto.NotificationPreferenceRequest;
import com.service.teammanagementv2.notification.dto.NotificationPreferenceResponse;
import com.service.teammanagementv2.notification.dto.NotificationResponse;
import com.service.teammanagementv2.notification.repository.NotificationDeviceRepository;
import com.service.teammanagementv2.notification.repository.NotificationPushDeliveryRepository;
import com.service.teammanagementv2.notification.repository.NotificationRepository;
import com.service.teammanagementv2.notification.repository.NotificationSettingRepository;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class NotificationService {

    public static final String DAILY_REPORT_REMINDER = "DAILY_REPORT_REMINDER";

    private final NotificationRepository notificationRepository;
    private final NotificationDeviceRepository deviceRepository;
    private final NotificationPushDeliveryRepository deliveryRepository;
    private final NotificationSettingRepository settingRepository;
    private final UserAccountRepository userRepository;
    private final DailyReportRepository reportRepository;
    private final DeviceFingerprintService fingerprintService;
    private final SessionLifetimeProperties sessionProperties;
    private final PushProperties pushProperties;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository,
                               NotificationDeviceRepository deviceRepository,
                               NotificationPushDeliveryRepository deliveryRepository,
                               NotificationSettingRepository settingRepository,
                               UserAccountRepository userRepository,
                               DailyReportRepository reportRepository,
                               DeviceFingerprintService fingerprintService,
                               SessionLifetimeProperties sessionProperties,
                               PushProperties pushProperties, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.deviceRepository = deviceRepository;
        this.deliveryRepository = deliveryRepository;
        this.settingRepository = settingRepository;
        this.userRepository = userRepository;
        this.reportRepository = reportRepository;
        this.fingerprintService = fingerprintService;
        this.sessionProperties = sessionProperties;
        this.pushProperties = pushProperties;
        this.clock = clock;
    }

    public PageResponse<NotificationResponse> list(CurrentUser actor, int page, int size) {
        Page<Notification> notifications = notificationRepository.findByRecipientUserIdOrderByCreatedAtDescIdDesc(
                actor.getUserId(), PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50)));
        return new PageResponse<>(notifications.getContent().stream().map(NotificationResponse::new).toList(),
                notifications.getNumber(), notifications.getSize(), notifications.getTotalElements(),
                notifications.getTotalPages(), notifications.isFirst(), notifications.isLast());
    }

    public long unreadCount(CurrentUser actor) {
        return notificationRepository.countByRecipientUserIdAndReadAtIsNullAndResolvedAtIsNull(actor.getUserId());
    }

    @Transactional
    public NotificationResponse markRead(CurrentUser actor, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndRecipientUserId(notificationId, actor.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
        notification.markRead(clock.instant());
        return new NotificationResponse(notification);
    }

    public NotificationPreferenceResponse myPreference(CurrentUser actor) {
        UserAccount user = requireUser(actor.getUserId());
        return preference(globalEnabled(), user.isPushNotificationsEnabled());
    }

    @Transactional
    public NotificationPreferenceResponse updateMyPreference(CurrentUser actor, NotificationPreferenceRequest request) {
        UserAccount user = requireUser(actor.getUserId());
        user.setPushNotificationsEnabled(request.getEnabled());
        if (!request.getEnabled()) disableUserPendingDeliveries(user.getId());
        return preference(globalEnabled(), user.isPushNotificationsEnabled());
    }

    public NotificationPreferenceResponse userPreference(CurrentUser actor, Long targetUserId) {
        requireAdmin(actor);
        UserAccount user = requireUser(targetUserId);
        return preference(globalEnabled(), user.isPushNotificationsEnabled());
    }

    @Transactional
    public NotificationPreferenceResponse updateUserPreference(CurrentUser actor, Long targetUserId,
                                                               NotificationPreferenceRequest request) {
        requireAdmin(actor);
        UserAccount user = requireUser(targetUserId);
        user.setPushNotificationsEnabled(request.getEnabled());
        if (!request.getEnabled()) disableUserPendingDeliveries(user.getId());
        return preference(globalEnabled(), user.isPushNotificationsEnabled());
    }

    public NotificationPreferenceResponse globalPreference(CurrentUser actor) {
        requireSystemAdmin(actor);
        return preference(globalEnabled(), true);
    }

    @Transactional
    public NotificationPreferenceResponse updateGlobalPreference(CurrentUser actor, NotificationPreferenceRequest request) {
        requireSystemAdmin(actor);
        NotificationSetting setting = settingRepository.findById(1L)
                .orElseGet(() -> settingRepository.save(new NotificationSetting(1L, true)));
        setting.setGlobalPushEnabled(request.getEnabled());
        if (!request.getEnabled()) deliveryRepository.skipAllPending();
        return preference(setting.isGlobalPushEnabled(), true);
    }

    @Transactional
    public void registerDevice(CurrentUser actor, NotificationDeviceRequest request, HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(false);
        if (session == null || session.getId() == null) {
            throw new BusinessException(ErrorCode.AUTH_UNAUTHORIZED);
        }
        Object authenticatedAtValue = session.getAttribute(
                com.service.teammanagementv2.common.security.SessionAbsoluteLifetimeFilter.AUTHENTICATED_AT_ATTRIBUTE);
        Instant authenticatedAt = authenticatedAtValue instanceof Instant instant ? instant : session.getCreationTime() > 0
                ? Instant.ofEpochMilli(session.getCreationTime()) : clock.instant();
        Instant expiresAt = authenticatedAt.plus(sessionProperties.getAbsoluteLifetime());
        Instant now = clock.instant();
        if (!expiresAt.isAfter(now)) throw new BusinessException(ErrorCode.AUTH_SESSION_EXPIRED);
        String token = request.getToken().trim();
        String tokenHash = fingerprintService.tokenHash(token);
        String sessionFingerprint = fingerprintService.sessionFingerprint(session.getId());
        deviceRepository.upsertDevice(actor.getUserId(), tokenHash, token, sessionFingerprint,
                request.getDeviceLabel(), now, expiresAt);
    }

    @Transactional
    public void unregisterDevice(CurrentUser actor, NotificationDeviceRequest request, HttpServletRequest httpRequest) {
        String tokenHash = fingerprintService.tokenHash(request.getToken().trim());
        Optional<NotificationDevice> found = deviceRepository.findByTokenHash(tokenHash);
        if (found.isEmpty()) return;
        NotificationDevice device = found.get();
        if (!device.getUserId().equals(actor.getUserId())) return;
        String fingerprint = currentSessionFingerprint(httpRequest);
        if (fingerprint != null && !fingerprint.equals(device.getSessionFingerprint())) return;
        device.disable(clock.instant());
        skipPendingDeliveries(device.getId());
    }

    @Transactional
    public void disableCurrentSessionDevices(CurrentUser actor, HttpServletRequest request) {
        String fingerprint = currentSessionFingerprint(request);
        if (fingerprint == null) return;
        Instant now = clock.instant();
        deviceRepository.findByUserIdAndSessionFingerprintAndDisabledAtIsNull(actor.getUserId(), fingerprint)
                .forEach(device -> {
                    device.disable(now);
                    skipPendingDeliveries(device.getId());
                });
    }

    @Transactional
    public void disableAllUserDevices(Long userId) {
        Instant now = clock.instant();
        deviceRepository.findByUserIdAndDisabledAtIsNull(userId).forEach(device -> {
            device.disable(now);
            skipPendingDeliveries(device.getId());
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean createDailyReportReminder(Long userId, LocalDate reportDate) {
        if (reportRepository.existsByUserIdAndReportDate(userId, reportDate)) return false;
        Instant now = clock.instant();
        int inserted = notificationRepository.insertDailyReportReminderIfAbsent(userId, "Chưa gửi báo cáo ngày",
                "Bạn chưa gửi báo cáo ngày " + reportDate + ". Hãy hoàn tất trước 06:00.", reportDate, now);
        if (inserted == 0) return false;
        Notification notification = notificationRepository.findByRecipientUserIdAndTypeAndReferenceDate(
                        userId, DAILY_REPORT_REMINDER, reportDate)
                .orElseThrow(() -> new IllegalStateException("Inserted reminder notification could not be loaded"));
        if (!pushProperties.isEnabled() || !globalEnabled()) return true;
        UserAccount user = userRepository.findByIdWithTeam(userId).orElse(null);
        if (user == null || !user.isPushNotificationsEnabled()) return true;
        deviceRepository.findByUserIdAndDisabledAtIsNullAndExpiresAtAfter(userId, now).stream()
                .filter(device -> device.getExpiresAt().isAfter(clock.instant()))
                .forEach(device -> deliveryRepository.save(new NotificationPushDelivery(notification, device, now)));
        return true;
    }

    @Transactional
    public void resolveDailyReportReminder(Long userId, LocalDate reportDate) {
        Instant now = clock.instant();
        notificationRepository.resolveReminder(userId, DAILY_REPORT_REMINDER, reportDate, now);
        notificationRepository.findByRecipientUserIdAndTypeAndReferenceDate(userId, DAILY_REPORT_REMINDER, reportDate)
                .ifPresent(notification -> deliveryRepository.findByNotificationId(notification.getId()).stream()
                        .filter(delivery -> "PENDING".equals(delivery.getStatus()) || "FAILED".equals(delivery.getStatus()))
                        .forEach(NotificationPushDelivery::skipped));
    }

    private UserAccount requireUser(Long userId) {
        return userRepository.findByIdWithTeam(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    private boolean globalEnabled() {
        return settingRepository.findById(1L).map(NotificationSetting::isGlobalPushEnabled).orElse(true);
    }

    private NotificationPreferenceResponse preference(boolean global, boolean user) {
        return new NotificationPreferenceResponse(global, user, global && user && pushProperties.isEnabled());
    }

    private void disableUserPendingDeliveries(Long userId) {
        deviceRepository.findByUserIdAndDisabledAtIsNull(userId).forEach(device -> skipPendingDeliveries(device.getId()));
    }

    private void skipPendingDeliveries(Long deviceId) {
        deliveryRepository.findByDevice_IdAndStatusIn(deviceId, List.of("PENDING", "FAILED"))
                .forEach(NotificationPushDelivery::skipped);
    }

    private String currentSessionFingerprint(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session == null ? null : fingerprintService.sessionFingerprint(session.getId());
    }

    private void requireAdmin(CurrentUser actor) {
        if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
    }

    private void requireSystemAdmin(CurrentUser actor) {
        if (actor.getRole() != UserRole.SYSTEM_ADMIN) throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
    }
}
