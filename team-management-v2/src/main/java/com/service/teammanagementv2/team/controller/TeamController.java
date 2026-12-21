package com.service.teammanagementv2.team.controller;

import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.team.dto.TeamRequest;
import com.service.teammanagementv2.team.dto.TeamResponse;
import com.service.teammanagementv2.team.dto.TeamStatusRequest;
import com.service.teammanagementv2.team.dto.TeamLeaderRequest;
import com.service.teammanagementv2.team.dto.TeamDetailResponse;
import com.service.teammanagementv2.team.service.TeamService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/service/teams")
public class TeamController {

    private final TeamService teamService;
    private final CurrentUserProvider currentUserProvider;

    public TeamController(TeamService teamService, CurrentUserProvider currentUserProvider) {
        this.teamService = teamService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    public List<TeamResponse> list() {
        return teamService.list(currentUserProvider.getRequiredUser());
    }

    @PostMapping
    public TeamResponse create(@Valid @RequestBody TeamRequest request) {
        return teamService.create(currentUserProvider.getRequiredUser(), request);
    }

    @GetMapping("/{teamId}")
    public TeamDetailResponse get(@PathVariable Long teamId) {
        return teamService.get(currentUserProvider.getRequiredUser(), teamId);
    }

    @GetMapping("/{teamId}/members")
    public List<com.service.teammanagementv2.user.dto.UserSummaryResponse> members(@PathVariable Long teamId) {
        return teamService.members(currentUserProvider.getRequiredUser(), teamId);
    }

    @PutMapping("/{teamId}")
    public TeamResponse update(@PathVariable Long teamId, @Valid @RequestBody TeamRequest request) {
        return teamService.update(currentUserProvider.getRequiredUser(), teamId, request);
    }

    @PatchMapping("/{teamId}/status")
    public TeamResponse changeStatus(@PathVariable Long teamId, @Valid @RequestBody TeamStatusRequest request) {
        return teamService.changeStatus(currentUserProvider.getRequiredUser(), teamId, request.getStatus(), request.getExpectedVersion());
    }

    @PutMapping("/{teamId}/leader")
    public TeamDetailResponse assignLeader(@PathVariable Long teamId, @Valid @RequestBody TeamLeaderRequest request) {
        return teamService.assignLeader(currentUserProvider.getRequiredUser(), teamId, request.getUserId(), request.getExpectedVersion());
    }
}
