package com.service.teammanagementv2.auth.dto;

import lombok.Getter;

import java.time.Instant;

@Getter
public class LoginResponse {

    private final AuthUserResponse user;
    private final Instant authenticatedAt;

    public LoginResponse(AuthUserResponse user, Instant authenticatedAt) {
        this.user = user;
        this.authenticatedAt = authenticatedAt;
    }
}
