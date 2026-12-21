package com.service.teammanagementv2.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "notifications", schema = "app")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recipient_user_id", nullable = false)
    private Long recipientUserId;

    @Column(nullable = false, length = 50)
    private String type;

    @Column(nullable = false, length = 180)
    private String title;

    @Column(nullable = false, length = 1000)
    private String body;

    @Column(name = "target_path", nullable = false, length = 255)
    private String targetPath;

    @Column(name = "reference_date")
    private LocalDate referenceDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    public Notification(Long recipientUserId, String type, String title, String body,
                        String targetPath, LocalDate referenceDate, Instant createdAt) {
        this.recipientUserId = recipientUserId;
        this.type = type;
        this.title = title;
        this.body = body;
        this.targetPath = targetPath;
        this.referenceDate = referenceDate;
        this.createdAt = createdAt;
    }

    public void markRead(Instant at) {
        if (readAt == null) readAt = at;
    }

    public void resolve(Instant at) {
        if (resolvedAt == null) resolvedAt = at;
    }
}
