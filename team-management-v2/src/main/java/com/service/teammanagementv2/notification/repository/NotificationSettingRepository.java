package com.service.teammanagementv2.notification.repository;

import com.service.teammanagementv2.notification.domain.NotificationSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationSettingRepository extends JpaRepository<NotificationSetting, Long> {
}
