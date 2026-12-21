package com.service.teammanagementv2.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class NotificationDeviceRequest {

    @NotBlank
    @Size(max = 4096)
    private String token;

    @Size(max = 300)
    private String deviceLabel;
}
