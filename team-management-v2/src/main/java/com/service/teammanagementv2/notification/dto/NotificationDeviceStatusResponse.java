package com.service.teammanagementv2.notification.dto;

import lombok.Getter;

@Getter
public class NotificationDeviceStatusResponse {

    private final boolean registered;
    private final boolean removed;

    public NotificationDeviceStatusResponse(boolean registered, boolean removed) {
        this.registered = registered;
        this.removed = removed;
    }
}
