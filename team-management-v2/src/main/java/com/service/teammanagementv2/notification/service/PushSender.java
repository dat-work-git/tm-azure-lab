package com.service.teammanagementv2.notification.service;

public interface PushSender {
    void send(String token, String title, String body, String targetPath);
}
