package com.service.teammanagementv2.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "notification_devices", schema = "app")
public class NotificationDevice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "fcm_token", nullable = false, columnDefinition = "TEXT")
    private String fcmToken;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "session_fingerprint", nullable = false, length = 64)
    private String sessionFingerprint;

    @Column(name = "device_label", length = 300)
    private String deviceLabel;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "disabled_at")
    private Instant disabledAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public NotificationDevice(Long userId, String tokenHash, String fcmToken, String sessionFingerprint,
                              String deviceLabel, Instant now, Instant expiresAt) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.fcmToken = fcmToken;
        this.sessionFingerprint = sessionFingerprint;
        this.deviceLabel = deviceLabel;
        this.lastSeenAt = now;
        this.expiresAt = expiresAt;
        this.createdAt = now;
    }

    public void rebind(Long userId, String fcmToken, String sessionFingerprint, String deviceLabel,
                       Instant now, Instant expiresAt) {
        this.userId = userId;
        this.fcmToken = fcmToken;
        this.sessionFingerprint = sessionFingerprint;
        this.deviceLabel = deviceLabel;
        this.lastSeenAt = now;
        this.expiresAt = expiresAt;
        this.disabledAt = null;
    }

    public void disable(Instant now) {
        if (disabledAt == null) disabledAt = now;
    }
}
