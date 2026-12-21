package com.service.teammanagementv2.auth.dto;

import lombok.Getter;

@Getter
public class LogoutResponse {

    private final boolean loggedOut;

    public LogoutResponse() {
        this.loggedOut = true;
    }
}
