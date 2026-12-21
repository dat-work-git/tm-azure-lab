package com.service.teammanagementv2.user.controller;

import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.user.dto.UserResponse;
import com.service.teammanagementv2.user.service.AvatarService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/service/users/me/avatar")
public class MyAvatarController {

    private final AvatarService avatarService;
    private final CurrentUserProvider currentUserProvider;

    public MyAvatarController(AvatarService avatarService, CurrentUserProvider currentUserProvider) {
        this.avatarService = avatarService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UserResponse upload(@RequestParam("avatar") MultipartFile avatar,
                               @RequestParam("expectedVersion") Long expectedVersion) {
        return avatarService.upload(currentUserProvider.getRequiredUser(), avatar, expectedVersion);
    }

    @DeleteMapping
    public UserResponse remove(@RequestParam("expectedVersion") Long expectedVersion) {
        return avatarService.remove(currentUserProvider.getRequiredUser(), expectedVersion);
    }
}
