package com.service.teammanagementv2.notification.dto;

import lombok.Getter;

@Getter
public class NotificationPreferenceResponse {

    private final boolean globalEnabled;
    private final boolean userEnabled;
    private final boolean effectiveEnabled;

    public NotificationPreferenceResponse(boolean globalEnabled, boolean userEnabled, boolean effectiveEnabled) {
        this.globalEnabled = globalEnabled;
        this.userEnabled = userEnabled;
        this.effectiveEnabled = effectiveEnabled;
    }
}
