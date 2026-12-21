package com.service.teammanagementv2.user.controller;

import com.service.teammanagementv2.auth.dto.ChangePasswordRequest;
import com.service.teammanagementv2.auth.dto.LogoutResponse;
import com.service.teammanagementv2.auth.service.AuthService;
import com.service.teammanagementv2.common.security.CurrentUserProvider;
import jakarta.validation.Valid;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/service/users/me")
public class UserSecurityController {

    private final AuthService authService;
    private final CurrentUserProvider currentUserProvider;

    public UserSecurityController(AuthService authService, CurrentUserProvider currentUserProvider) {
        this.authService = authService;
        this.currentUserProvider = currentUserProvider;
    }

    @PutMapping("/password")
    public LogoutResponse changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(
                currentUserProvider.getRequiredUserForPasswordChange(),
                request.getCurrentPassword(),
                request.getNewPassword()
        );
        SecurityContextHolder.clearContext();
        return new LogoutResponse();
    }
}
