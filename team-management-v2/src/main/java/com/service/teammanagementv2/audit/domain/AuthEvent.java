package com.service.teammanagementv2.audit.domain;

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
@Table(name = "auth_events", schema = "app")
public class AuthEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "attempted_username", length = 80)
    private String attemptedUsername;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Column(nullable = false, length = 20)
    private String outcome;

    @Column(name = "reason_code", length = 80)
    private String reasonCode;

    /**
     * PostgreSQL stores this value as INET. Keep the Java-facing value as a
     * String while making Hibernate bind it with the PostgreSQL INET type.
     */
    @JdbcTypeCode(SqlTypes.INET)
    @Column(name = "ip_address", columnDefinition = "inet")
    private String ipAddress;

    @Column(name = "user_agent")
    private String userAgent;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public AuthEvent(Long userId, String attemptedUsername, String eventType, String outcome,
                     String reasonCode, String ipAddress, String userAgent, Instant createdAt) {
        this.userId = userId;
        this.attemptedUsername = attemptedUsername;
        this.eventType = eventType;
        this.outcome = outcome;
        this.reasonCode = reasonCode;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
        this.createdAt = createdAt;
    }
}
