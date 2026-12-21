package com.service.teammanagementv2.notification.dto;

import com.service.teammanagementv2.notification.domain.Notification;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;

@Getter
public class NotificationResponse {

    private final Long id;
    private final String type;
    private final String title;
    private final String body;
    private final String targetPath;
    private final LocalDate referenceDate;
    private final boolean read;
    private final boolean resolved;
    private final Instant createdAt;
    private final Instant readAt;

    public NotificationResponse(Notification notification) {
        this.id = notification.getId();
        this.type = notification.getType();
        this.title = notification.getTitle();
        this.body = notification.getBody();
        this.targetPath = notification.getTargetPath();
        this.referenceDate = notification.getReferenceDate();
        this.read = notification.getReadAt() != null;
        this.resolved = notification.getResolvedAt() != null;
        this.createdAt = notification.getCreatedAt();
        this.readAt = notification.getReadAt();
    }
}
