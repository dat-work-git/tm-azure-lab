package com.service.teammanagementv2.user.domain;

import com.service.teammanagementv2.common.persistence.BaseEntity;
import com.service.teammanagementv2.common.security.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "users", schema = "app")
public class UserAccount extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id")
    private Team team;

    @Column(nullable = false, length = 80)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(length = 255)
    private String email;

    @Column(length = 30)
    private String phone;

    @Column(name = "avatar_url")
    private String avatarUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status;

    // Legacy column retained for schema compatibility; no longer an authorization policy.
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "password_changed_at")
    private Instant passwordChangedAt;

    @Column(name = "auth_version", nullable = false)
    private long authVersion;

    @Column(name = "push_notifications_enabled", nullable = false)
    private boolean pushNotificationsEnabled = true;

    public UserAccount(
            Team team,
            String username,
            String passwordHash,
            String fullName,
            String email,
            String phone,
            com.service.teammanagementv2.common.security.UserRole role
    ) {
        this.team = team;
        this.username = username;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.role = role;
        this.status = UserStatus.ACTIVE;
        this.mustChangePassword = false;
        this.passwordChangedAt = Instant.now();
        this.authVersion = 0L;
    }

    public void markLogin(Instant loginAt) {
        this.lastLoginAt = loginAt;
    }

    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.passwordChangedAt = Instant.now();
        this.mustChangePassword = false;
        this.authVersion++;
    }

    public void updateProfile(String fullName, String email, String phone) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
    }

    public void changeAvatar(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public void changeAssignment(Team team, UserRole role) {
        this.team = team;
        this.role = role;
        this.authVersion++;
    }

    public void changeStatus(UserStatus status) {
        this.status = status;
        this.authVersion++;
    }

    public void revokeSessions() {
        this.authVersion++;
    }

    public void setPushNotificationsEnabled(boolean enabled) {
        this.pushNotificationsEnabled = enabled;
    }
}
