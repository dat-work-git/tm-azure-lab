package com.service.teammanagementv2.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "notification_settings", schema = "app")
public class NotificationSetting {

    @Id
    private Long id;

    @Column(name = "global_push_enabled", nullable = false)
    private boolean globalPushEnabled;

    public NotificationSetting(Long id, boolean enabled) {
        this.id = id;
        this.globalPushEnabled = enabled;
    }

    public void setGlobalPushEnabled(boolean enabled) {
        this.globalPushEnabled = enabled;
    }
}
