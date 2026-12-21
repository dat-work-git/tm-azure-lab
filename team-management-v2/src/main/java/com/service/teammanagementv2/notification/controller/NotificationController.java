package com.service.teammanagementv2.notification.controller;

import com.service.teammanagementv2.common.api.PageResponse;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.notification.dto.NotificationDeviceRequest;
import com.service.teammanagementv2.notification.dto.NotificationDeviceStatusResponse;
import com.service.teammanagementv2.notification.dto.NotificationPreferenceRequest;
import com.service.teammanagementv2.notification.dto.NotificationPreferenceResponse;
import com.service.teammanagementv2.notification.dto.NotificationResponse;
import com.service.teammanagementv2.notification.dto.NotificationUnreadCountResponse;
import com.service.teammanagementv2.notification.service.NotificationService;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/service/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUserProvider currentUserProvider;

    public NotificationController(NotificationService notificationService, CurrentUserProvider currentUserProvider) {
        this.notificationService = notificationService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/me")
    public PageResponse<NotificationResponse> list(@RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        return notificationService.list(currentUser(), page, size);
    }

    @GetMapping("/me/unread-count")
    public NotificationUnreadCountResponse unreadCount() {
        return new NotificationUnreadCountResponse(notificationService.unreadCount(currentUser()));
    }

    @PatchMapping("/me/{id}/read")
    public NotificationResponse markRead(@PathVariable Long id) {
        return notificationService.markRead(currentUser(), id);
    }

    @GetMapping("/preferences/me")
    public NotificationPreferenceResponse myPreference() {
        return notificationService.myPreference(currentUser());
    }

    @PatchMapping("/preferences/me")
    public NotificationPreferenceResponse updateMyPreference(@Valid @RequestBody NotificationPreferenceRequest request) {
        return notificationService.updateMyPreference(currentUser(), request);
    }

    @GetMapping("/preferences/global")
    public NotificationPreferenceResponse globalPreference() {
        return notificationService.globalPreference(currentUser());
    }

    @PatchMapping("/preferences/global")
    public NotificationPreferenceResponse updateGlobalPreference(@Valid @RequestBody NotificationPreferenceRequest request) {
        return notificationService.updateGlobalPreference(currentUser(), request);
    }

    @GetMapping("/preferences/users/{userId}")
    public NotificationPreferenceResponse userPreference(@PathVariable Long userId) {
        return notificationService.userPreference(currentUser(), userId);
    }

    @PatchMapping("/preferences/users/{userId}")
    public NotificationPreferenceResponse updateUserPreference(@PathVariable Long userId,
            @Valid @RequestBody NotificationPreferenceRequest request) {
        return notificationService.updateUserPreference(currentUser(), userId, request);
    }

    @PostMapping("/devices")
    public NotificationDeviceStatusResponse registerDevice(@Valid @RequestBody NotificationDeviceRequest request,
                                                            HttpServletRequest httpRequest) {
        notificationService.registerDevice(currentUser(), request, httpRequest);
        return new NotificationDeviceStatusResponse(true, false);
    }

    @PostMapping("/devices/unregister")
    public NotificationDeviceStatusResponse unregisterDevice(@Valid @RequestBody NotificationDeviceRequest request,
                                                              HttpServletRequest httpRequest) {
        notificationService.unregisterDevice(currentUser(), request, httpRequest);
        return new NotificationDeviceStatusResponse(false, true);
    }

    private CurrentUser currentUser() {
        return currentUserProvider.getRequiredUser();
    }
}
