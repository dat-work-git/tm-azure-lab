package com.service.teammanagementv2.dailyreport.controller;

import com.service.teammanagementv2.common.api.PageResponse;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.dailyreport.dto.DailyReportCurrentResponse;
import com.service.teammanagementv2.dailyreport.dto.DailyReportOverviewResponse;
import com.service.teammanagementv2.dailyreport.dto.DailyReportResponse;
import com.service.teammanagementv2.dailyreport.dto.DailyReportSaveRequest;
import com.service.teammanagementv2.dailyreport.dto.DailyReportSubmissionResponse;
import com.service.teammanagementv2.dailyreport.service.DailyReportExportService;
import com.service.teammanagementv2.dailyreport.service.DailyReportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/service/daily-reports")
public class DailyReportController {

    private final DailyReportService reportService;
    private final DailyReportExportService exportService;
    private final CurrentUserProvider currentUserProvider;

    public DailyReportController(DailyReportService reportService, DailyReportExportService exportService,
                                 CurrentUserProvider currentUserProvider) {
        this.reportService = reportService;
        this.exportService = exportService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/me/current")
    public DailyReportCurrentResponse current() {
        return reportService.getCurrent(currentUser());
    }

    @PutMapping("/me/current")
    public DailyReportResponse save(@Valid @RequestBody DailyReportSaveRequest request) {
        return reportService.saveCurrent(currentUser(), request);
    }

    @GetMapping
    public PageResponse<DailyReportResponse> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long teamId,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reportService.list(currentUser(), from, to, teamId, userId, page, size);
    }

    @GetMapping("/{id}")
    public DailyReportResponse get(@PathVariable Long id) {
        return reportService.get(currentUser(), id);
    }

    @GetMapping("/overview/today")
    public DailyReportOverviewResponse overviewToday(@RequestParam(required = false) Long teamId) {
        return reportService.overviewToday(currentUser(), teamId);
    }

    @GetMapping("/submissions/today")
    public PageResponse<DailyReportSubmissionResponse> submissionsToday(
            @RequestParam(required = false) Long teamId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return reportService.submissionsToday(currentUser(), teamId, page, size);
    }

    @GetMapping(value = "/export", produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public ResponseEntity<byte[]> export(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long teamId,
            @RequestParam(required = false) Long userId) {
        byte[] bytes = exportService.export(reportService.export(currentUser(), from, to, teamId, userId));
        String filename = "daily-reports-" + from + "-to-" + to + ".xlsx";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(bytes);
    }

    private CurrentUser currentUser() {
        return currentUserProvider.getRequiredUser();
    }
}
