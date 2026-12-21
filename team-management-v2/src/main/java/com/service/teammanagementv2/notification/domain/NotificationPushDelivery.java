package com.service.teammanagementv2.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "notification_push_deliveries", schema = "app")
public class NotificationPushDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notification_id", nullable = false)
    private Notification notification;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private NotificationDevice device;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "leased_until")
    private Instant leasedUntil;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "last_error_code", length = 80)
    private String lastErrorCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public NotificationPushDelivery(Notification notification, NotificationDevice device, Instant now) {
        this.notification = notification;
        this.device = device;
        this.status = "PENDING";
        this.nextAttemptAt = now;
        this.createdAt = now;
    }

    public void claim(Instant until) {
        this.status = "SENDING";
        this.attempts++;
        this.leasedUntil = until;
    }

    public void sent(Instant at) {
        this.status = "SENT";
        this.sentAt = at;
        this.leasedUntil = null;
        this.lastErrorCode = null;
    }

    public void skipped() {
        this.status = "SKIPPED";
        this.leasedUntil = null;
    }

    public void failed(String code, Instant retryAt, boolean retryable) {
        this.status = retryable ? "FAILED" : "SKIPPED";
        this.lastErrorCode = code;
        this.nextAttemptAt = retryAt;
        this.leasedUntil = null;
    }
}
