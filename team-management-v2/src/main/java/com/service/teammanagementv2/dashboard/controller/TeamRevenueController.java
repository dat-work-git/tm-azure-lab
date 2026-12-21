package com.service.teammanagementv2.dashboard.controller;

import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.dashboard.dto.TeamRevenueResponse;
import com.service.teammanagementv2.dashboard.service.TeamRevenueService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/service/dashboard/team-revenue")
public class TeamRevenueController {
    private final TeamRevenueService service;
    private final CurrentUserProvider currentUser;

    public TeamRevenueController(TeamRevenueService service, CurrentUserProvider currentUser) {
        this.service = service; this.currentUser = currentUser;
    }

    @GetMapping
    public TeamRevenueResponse summary(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodStart) {
        return service.summary(currentUser.getRequiredUser(), periodStart);
    }

    @GetMapping("/{teamId}")
    public TeamRevenueResponse.Details details(@PathVariable Long teamId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodStart) {
        return service.details(currentUser.getRequiredUser(), teamId, periodStart);
    }
}
