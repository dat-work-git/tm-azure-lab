package com.service.teammanagementv2.schedule.controller;

import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.schedule.dto.ScheduleResponse;
import com.service.teammanagementv2.schedule.dto.ScheduleSubmitRequest;
import com.service.teammanagementv2.schedule.dto.ScheduleEntryOffRequest;
import com.service.teammanagementv2.schedule.dto.ShiftResponse;
import com.service.teammanagementv2.schedule.dto.ScheduleSummaryResponse;
import com.service.teammanagementv2.schedule.dto.ScheduleTeamsOverviewResponse;
import com.service.teammanagementv2.schedule.service.ScheduleExportService;
import com.service.teammanagementv2.schedule.service.ScheduleOverviewService;
import com.service.teammanagementv2.schedule.service.ScheduleService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/service")
public class ScheduleController {

    private final ScheduleService scheduleService;
    private final CurrentUserProvider currentUserProvider;
    private final ScheduleOverviewService overviewService;
    private final ScheduleExportService exportService;

    public ScheduleController(ScheduleService scheduleService, CurrentUserProvider currentUserProvider,
                              ScheduleOverviewService overviewService, ScheduleExportService exportService) {
        this.scheduleService = scheduleService;
        this.currentUserProvider = currentUserProvider;
        this.overviewService = overviewService;
        this.exportService = exportService;
    }

    @GetMapping("/shifts")
    public List<ShiftResponse> shifts() {
        return scheduleService.shifts();
    }

    @GetMapping("/schedules/me")
    public ScheduleResponse mySchedule(
            @RequestParam("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart
    ) {
        return scheduleService.get(currentUserProvider.getRequiredUser(), null, weekStart);
    }

    @GetMapping("/schedules/registration-window")
    public com.service.teammanagementv2.schedule.dto.ScheduleRegistrationWindowResponse registrationWindow(
            @RequestParam(value = "weekStart", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart
    ) {
        currentUserProvider.getRequiredUser();
        return scheduleService.registrationWindow(weekStart);
    }

    @PutMapping("/schedules/me/{weekStart}")
    public ScheduleResponse replaceMySchedule(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            @Valid @RequestBody ScheduleSubmitRequest request
    ) {
        return scheduleService.replaceMine(currentUserProvider.getRequiredUser(), weekStart, request);
    }

    @GetMapping("/schedules")
    public ScheduleResponse schedule(
            @RequestParam("userId") Long userId,
            @RequestParam("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart
    ) {
        return scheduleService.get(currentUserProvider.getRequiredUser(), userId, weekStart);
    }

    @GetMapping("/schedules/summary")
    public ScheduleSummaryResponse summary(
            @RequestParam("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            @RequestParam(value = "teamId", required = false) Long teamId
    ) {
        return scheduleService.summary(currentUserProvider.getRequiredUser(), teamId, weekStart);
    }

    @PatchMapping("/schedules/entries/{entryId}/off")
    public ScheduleResponse markEntryOff(@PathVariable Long entryId,
                                         @Valid @RequestBody ScheduleEntryOffRequest request) {
        return scheduleService.markEntryOff(currentUserProvider.getRequiredUser(), entryId, request);
    }

    @GetMapping("/schedules/teams-overview")
    public ScheduleTeamsOverviewResponse teamsOverview(
            @RequestParam("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart
    ) {
        return overviewService.allTeams(currentUserProvider.getRequiredUser(), weekStart);
    }

    @GetMapping("/schedules/management")
    public List<ScheduleResponse> managementSchedules(
            @RequestParam("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart
    ) {
        return scheduleService.managementSchedules(currentUserProvider.getRequiredUser(), weekStart);
    }

    @GetMapping(value = "/schedules/export", produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public ResponseEntity<byte[]> export(
            @RequestParam("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            @RequestParam(value = "teamId", required = false) Long teamId
    ) {
        byte[] bytes = exportService.export(currentUserProvider.getRequiredUser(), weekStart, teamId);
        String scope = teamId == null ? "tat-ca-team" : "team-" + teamId;
        String filename = "lich-lam_" + weekStart + "_" + weekStart.plusDays(6) + "_" + scope + ".xlsx";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(bytes);
    }
}
