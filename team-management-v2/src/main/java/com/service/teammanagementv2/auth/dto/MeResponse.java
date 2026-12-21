package com.service.teammanagementv2.auth.dto;

import com.service.teammanagementv2.common.security.CurrentUser;
import lombok.Getter;

@Getter
public class MeResponse {

    private final AuthUserResponse user;

    public MeResponse(CurrentUser user) {
        this.user = new AuthUserResponse(user);
    }

    public MeResponse(AuthUserResponse user) {
        this.user = user;
    }
}
