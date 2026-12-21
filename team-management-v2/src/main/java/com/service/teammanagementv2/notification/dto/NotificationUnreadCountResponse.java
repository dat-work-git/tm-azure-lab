package com.service.teammanagementv2.notification.dto;

import lombok.Getter;

@Getter
public class NotificationUnreadCountResponse {
    private final long count;

    public NotificationUnreadCountResponse(long count) {
        this.count = count;
    }
}
