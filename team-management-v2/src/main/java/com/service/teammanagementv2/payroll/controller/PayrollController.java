package com.service.teammanagementv2.payroll.controller;

import com.service.teammanagementv2.common.api.PageResponse;
import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.payroll.dto.PayrollDtos;
import com.service.teammanagementv2.payroll.service.PayrollService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/service/payroll")
public class PayrollController {
    private final PayrollService payrollService;
    private final CurrentUserProvider currentUserProvider;

    public PayrollController(PayrollService payrollService, CurrentUserProvider currentUserProvider) {
        this.payrollService=payrollService; this.currentUserProvider=currentUserProvider;
    }

    @GetMapping("/periods/current")
    public PayrollDtos.CurrentPeriodResponse current() { return payrollService.currentPeriod(); }

    @PostMapping("/periods/current")
    public PayrollDtos.PeriodResponse ensureCurrent() {
        return payrollService.ensureCurrentPeriod(currentUserProvider.getRequiredUser());
    }

    @GetMapping("/periods")
    public List<PayrollDtos.PeriodResponse> periods() { return payrollService.listPeriods(currentUserProvider.getRequiredUser()); }

    @PostMapping("/periods")
    public PayrollDtos.PeriodResponse create(@RequestBody PayrollDtos.PeriodCreateRequest request) {
        return payrollService.createPeriod(currentUserProvider.getRequiredUser(),request.getPeriodStart());
    }

    @GetMapping("/periods/{periodId}/configuration")
    public PayrollDtos.ConfigurationResponse configuration(@PathVariable Long periodId) {
        return payrollService.configuration(currentUserProvider.getRequiredUser(),periodId);
    }

    @PostMapping("/periods/{periodId}/synchronize-members")
    public PayrollDtos.ConfigurationResponse synchronizeMembers(@PathVariable Long periodId,
                                                                 @RequestBody PayrollDtos.CalculateRequest request) {
        return payrollService.synchronizeMembers(currentUserProvider.getRequiredUser(),periodId,request.getExpectedVersion());
    }

    @PutMapping("/periods/{periodId}/members/{userId}")
    public PayrollDtos.ConfigurationResponse updateMember(@PathVariable Long periodId,@PathVariable Long userId,
                                                           @RequestBody PayrollDtos.MemberUpdateRequest request) {
        return payrollService.updateMember(currentUserProvider.getRequiredUser(),periodId,userId,request);
    }

    @PostMapping("/periods/{periodId}/copy-configuration")
    public PayrollDtos.ConfigurationResponse copyConfiguration(@PathVariable Long periodId,
                                                                @RequestBody PayrollDtos.CopyConfigurationRequest request) {
        return payrollService.copyConfiguration(currentUserProvider.getRequiredUser(),periodId,request);
    }

    @PostMapping({"/periods/{periodId}/save", "/periods/{periodId}/calculate"})
    public PayrollDtos.RunResponse calculate(@PathVariable Long periodId,@RequestBody PayrollDtos.CalculateRequest request) {
        return payrollService.calculate(currentUserProvider.getRequiredUser(),periodId,request.getExpectedVersion());
    }

    @GetMapping("/periods/{periodId}/preview")
    public PayrollDtos.PreviewResponse preview(@PathVariable Long periodId,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size,
            @RequestParam(required=false) Long teamId, @RequestParam(required=false) Long userId) {
        return payrollService.preview(currentUserProvider.getRequiredUser(), periodId, page, size, teamId, userId);
    }

    @GetMapping("/periods/{periodId}/members/{userId}/contracts")
    public PageResponse<PayrollDtos.ContractSourceResponse> previewContracts(@PathVariable Long periodId, @PathVariable Long userId,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return payrollService.previewContracts(currentUserProvider.getRequiredUser(), periodId, userId, page, size);
    }

    @GetMapping("/periods/{periodId}/source-status")
    public PayrollDtos.SourceStatusResponse sourceStatus(@PathVariable Long periodId) {
        return payrollService.sourceStatus(currentUserProvider.getRequiredUser(),periodId);
    }

    @GetMapping("/periods/{periodId}/runs")
    public List<PayrollDtos.RunResponse> runs(@PathVariable Long periodId) {
        return payrollService.runs(currentUserProvider.getRequiredUser(),periodId);
    }

    @GetMapping("/periods/{periodId}/summary")
    public PayrollDtos.SummaryResponse summary(@PathVariable Long periodId,
                                                @RequestParam(required=false) Long runId) {
        return payrollService.summary(currentUserProvider.getRequiredUser(),periodId,runId);
    }

    @GetMapping("/periods/{periodId}/items")
    public PageResponse<PayrollDtos.ItemResponse> items(@PathVariable Long periodId,
            @RequestParam(required=false) Long runId,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size,@RequestParam(required=false) Long teamId,
            @RequestParam(required=false) Long userId) {
        return payrollService.items(currentUserProvider.getRequiredUser(),periodId,runId,page,size,teamId,userId);
    }

    @GetMapping("/items/{itemId}")
    public PayrollDtos.ItemResponse item(@PathVariable Long itemId) {
        return payrollService.item(currentUserProvider.getRequiredUser(),itemId);
    }

    @GetMapping("/items/{itemId}/contracts")
    public PageResponse<PayrollDtos.ContractSourceResponse> contracts(@PathVariable Long itemId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return payrollService.contracts(currentUserProvider.getRequiredUser(),itemId,page,size);
    }

    @GetMapping(value="/periods/{periodId}/export",produces="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public ResponseEntity<byte[]> export(@PathVariable Long periodId,@RequestParam(required=false) Long runId,
            @RequestParam(required=false) Long teamId,@RequestParam(required=false) Long userId,
            @RequestParam(defaultValue="false") boolean live) {
        byte[] workbook=live ? payrollService.exportPreview(currentUserProvider.getRequiredUser(),periodId,teamId,userId)
                : payrollService.export(currentUserProvider.getRequiredUser(),periodId,runId,teamId,userId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"payroll-"+periodId+".xlsx\"")
                .header(HttpHeaders.CACHE_CONTROL,"no-store, private").body(workbook);
    }
}
