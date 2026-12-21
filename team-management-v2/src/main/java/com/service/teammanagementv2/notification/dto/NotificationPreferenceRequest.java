package com.service.teammanagementv2.notification.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class NotificationPreferenceRequest {

    @NotNull
    private Boolean enabled;
}
