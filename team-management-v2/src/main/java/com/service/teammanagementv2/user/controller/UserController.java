package com.service.teammanagementv2.user.controller;

import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.user.dto.UserCreateRequest;
import com.service.teammanagementv2.user.dto.UserResponse;
import com.service.teammanagementv2.user.dto.UserUpdateRequest;
import com.service.teammanagementv2.user.dto.UserAssignmentRequest;
import com.service.teammanagementv2.user.dto.UserManagementUpdateRequest;
import com.service.teammanagementv2.user.dto.UserStatusRequest;
import com.service.teammanagementv2.user.dto.UserResetPasswordRequest;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.auth.dto.LogoutResponse;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/service/users")
public class UserController {

    private final UserService userService;
    private final CurrentUserProvider currentUserProvider;

    public UserController(UserService userService, CurrentUserProvider currentUserProvider) {
        this.userService = userService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    public List<UserResponse> list(
            @RequestParam(value = "teamId", required = false) Long teamId,
            @RequestParam(value = "role", required = false) UserRole role,
            @RequestParam(value = "status", required = false) UserStatus status,
            @RequestParam(value = "keyword", required = false) String keyword
    ) {
        return userService.list(currentUserProvider.getRequiredUser(), teamId, role, status, keyword);
    }

    @PostMapping
    public UserResponse create(@Valid @RequestBody UserCreateRequest request) {
        return userService.create(currentUserProvider.getRequiredUser(), request);
    }

    @GetMapping("/{userId}")
    public UserResponse get(@PathVariable Long userId) {
        return userService.get(currentUserProvider.getRequiredUser(), userId);
    }

    @PutMapping("/{userId}")
    public UserResponse update(@PathVariable Long userId, @Valid @RequestBody UserUpdateRequest request) {
        return userService.update(currentUserProvider.getRequiredUser(), userId, request);
    }

    @PutMapping("/{userId}/management")
    public UserResponse manage(@PathVariable Long userId,
                               @Valid @RequestBody UserManagementUpdateRequest request) {
        return userService.manage(currentUserProvider.getRequiredUser(), userId, request);
    }

    @PutMapping("/{userId}/assignment")
    public UserResponse assign(@PathVariable Long userId, @Valid @RequestBody UserAssignmentRequest request) {
        return userService.assign(currentUserProvider.getRequiredUser(), userId, request);
    }

    @PatchMapping("/{userId}/status")
    public UserResponse changeStatus(@PathVariable Long userId, @Valid @RequestBody UserStatusRequest request) {
        return userService.changeStatus(currentUserProvider.getRequiredUser(), userId, request.getStatus(), request.getExpectedVersion());
    }

    @PutMapping("/{userId}/password")
    public LogoutResponse resetPassword(@PathVariable Long userId, @Valid @RequestBody UserResetPasswordRequest request) {
        userService.resetPassword(currentUserProvider.getRequiredUser(), userId, request.getPassword(), request.getExpectedVersion());
        return new LogoutResponse();
    }

    @DeleteMapping("/{userId}/sessions")
    public LogoutResponse forceLogout(@PathVariable Long userId,
                                      @RequestParam(value = "expectedVersion") Long expectedVersion) {
        userService.forceLogout(currentUserProvider.getRequiredUser(), userId, expectedVersion);
        return new LogoutResponse();
    }
}
