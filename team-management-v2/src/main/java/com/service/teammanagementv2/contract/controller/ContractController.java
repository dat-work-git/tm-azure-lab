package com.service.teammanagementv2.contract.controller;

import com.service.teammanagementv2.common.api.PageResponse;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.contract.domain.ContractStatus;
import com.service.teammanagementv2.contract.dto.ContractRequest;
import com.service.teammanagementv2.contract.dto.ContractResponse;
import com.service.teammanagementv2.contract.dto.ContractCommissionCollectionRequest;
import com.service.teammanagementv2.contract.dto.ContractNoteRequest;
import com.service.teammanagementv2.contract.dto.ContractOwnerOptionResponse;
import com.service.teammanagementv2.contract.dto.RevenueSummaryResponse;
import com.service.teammanagementv2.contract.dto.RevenueMemberResponse;
import com.service.teammanagementv2.contract.dto.RevenueTeamResponse;
import com.service.teammanagementv2.contract.service.ContractService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/service/contracts")
public class ContractController {

    private final ContractService contractService;
    private final CurrentUserProvider currentUserProvider;

    public ContractController(
            ContractService contractService,
            CurrentUserProvider currentUserProvider
    ) {
        this.contractService = contractService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    public PageResponse<ContractResponse> list(
            @RequestParam(value = "status", defaultValue = "ACTIVE") String status,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size
            ,@RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "teamId", required = false) Long teamId,
            @RequestParam(value = "ownerUserId", required = false) Long ownerUserId
            ,@RequestParam(value = "sort", defaultValue = "closedDate,desc") String sort,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "scope", required = false) String scope
    ) {
        ContractStatus statusFilter = parseStatus(status);
        return contractService.list(currentUserProvider.getRequiredUser(), statusFilter, page, size, from, to, teamId, ownerUserId, sort, keyword, scope);
    }

    @GetMapping("/owners")
    public PageResponse<ContractOwnerOptionResponse> listOwnerOptions(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        return contractService.listContractOwnerOptions(currentUserProvider.getRequiredUser(), keyword, page, size);
    }

    private ContractStatus parseStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return ContractStatus.ACTIVE;
        }
        if ("ALL".equalsIgnoreCase(rawStatus.trim())) {
            return null;
        }
        try {
            return ContractStatus.valueOf(rawStatus.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
    }

    @GetMapping("/{id}")
    public ContractResponse get(@PathVariable Long id) {
        return contractService.get(currentUserProvider.getRequiredUser(), id);
    }

    @PostMapping
    public ContractResponse create(@Valid @RequestBody ContractRequest request) {
        return contractService.create(currentUserProvider.getRequiredUser(), request);
    }

    @PostMapping("/{id}/cancel")
    public ContractResponse cancel(@PathVariable Long id,
                                   @RequestParam(value = "expectedVersion") Long expectedVersion) {
        return contractService.cancel(currentUserProvider.getRequiredUser(), id, expectedVersion);
    }

    @PutMapping("/{id}")
    public ContractResponse update(
            @PathVariable Long id,
            @Valid @RequestBody ContractRequest request
    ) {
        return contractService.update(currentUserProvider.getRequiredUser(), id, request);
    }

    @PatchMapping("/{id}/commission-collection")
    public ContractResponse updateCommissionCollection(
            @PathVariable Long id,
            @Valid @RequestBody ContractCommissionCollectionRequest request
    ) {
        return contractService.updateCommissionCollection(currentUserProvider.getRequiredUser(), id, request);
    }

    @PatchMapping("/{id}/note")
    public ContractResponse updateNote(
            @PathVariable Long id,
            @Valid @RequestBody ContractNoteRequest request
    ) {
        return contractService.updateNote(currentUserProvider.getRequiredUser(), id, request);
    }

    @DeleteMapping("/{id}")
    public ContractResponse delete(@PathVariable Long id,
                                   @RequestParam(value = "expectedVersion") Long expectedVersion) {
        return contractService.cancel(currentUserProvider.getRequiredUser(), id, expectedVersion);
    }

    @GetMapping("/revenue/summary")
    public RevenueSummaryResponse revenueSummary(
            @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return contractService.revenueSummary(currentUserProvider.getRequiredUser(), from, to);
    }

    @GetMapping("/revenue/by-member")
    public List<RevenueMemberResponse> revenueByMember(
            @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return contractService.revenueByMember(currentUserProvider.getRequiredUser(), from, to);
    }

    @GetMapping("/revenue/by-team")
    public List<RevenueTeamResponse> revenueByTeam(
            @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return contractService.revenueByTeam(currentUserProvider.getRequiredUser(), from, to);
    }
}
