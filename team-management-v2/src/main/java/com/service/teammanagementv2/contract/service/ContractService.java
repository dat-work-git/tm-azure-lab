package com.service.teammanagementv2.contract.service;

import com.service.teammanagementv2.common.api.PageResponse;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.contract.domain.Contract;
import com.service.teammanagementv2.contract.domain.ContractStatus;
import com.service.teammanagementv2.contract.domain.DepositType;
import com.service.teammanagementv2.contract.dto.ContractRequest;
import com.service.teammanagementv2.contract.dto.ContractResponse;
import com.service.teammanagementv2.contract.dto.ContractCommissionCollectionRequest;
import com.service.teammanagementv2.contract.dto.ContractNoteRequest;
import com.service.teammanagementv2.contract.dto.ContractOwnerOptionResponse;
import com.service.teammanagementv2.contract.dto.RevenueSummaryResponse;
import com.service.teammanagementv2.contract.dto.RevenueMemberResponse;
import com.service.teammanagementv2.contract.dto.RevenueTeamResponse;
import com.service.teammanagementv2.contract.repository.ContractRepository;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Collections;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

@Service
@Transactional(readOnly = true)
public class ContractService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ContractRepository contractRepository;
    private final UserAccountRepository userRepository;
    private final RevenueCalculator revenueCalculator;
    private final AuditService auditService;

    public ContractService(
            ContractRepository contractRepository,
            UserAccountRepository userRepository,
            RevenueCalculator revenueCalculator,
            AuditService auditService
    ) {
        this.contractRepository = contractRepository;
        this.userRepository = userRepository;
        this.revenueCalculator = revenueCalculator;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<ContractResponse> list(CurrentUser actor, ContractStatus status, int page, int size) {
        return list(actor, status, page, size, null, null, null, null, "closedDate,desc");
    }

    @Transactional(readOnly = true)
    public PageResponse<ContractResponse> list(CurrentUser actor, ContractStatus status, int page, int size,
                                               LocalDate from, LocalDate to, Long teamId, Long ownerUserId) {
        return list(actor, status, page, size, from, to, teamId, ownerUserId, "closedDate,desc");
    }

    @Transactional(readOnly = true)
    public PageResponse<ContractResponse> list(CurrentUser actor, ContractStatus status, int page, int size,
                                               LocalDate from, LocalDate to, Long teamId, Long ownerUserId, String sort) {
        return list(actor, status, page, size, from, to, teamId, ownerUserId, sort, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<ContractResponse> list(CurrentUser actor, ContractStatus status, int page, int size,
                                               LocalDate from, LocalDate to, Long teamId, Long ownerUserId,
                                               String sort, String keyword) {
        return list(actor, status, page, size, from, to, teamId, ownerUserId, sort, keyword, null);
    }

    public PageResponse<ContractResponse> list(CurrentUser actor, ContractStatus status, int page, int size,
                                               LocalDate from, LocalDate to, Long teamId, Long ownerUserId,
                                               String sort, String keyword, String scope) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), parseSort(sort));
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        String normalizedKeyword = keyword == null ? null : keyword.trim();
        if (normalizedKeyword != null && normalizedKeyword.length() > 200) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        if (actor.getRole() == UserRole.USER) {
            teamId = null;
            ownerUserId = actor.getUserId();
        } else if (actor.getRole() == UserRole.LEADER) {
            if (actor.getTeamId() == null) {
                throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
            }
            if ("mine".equalsIgnoreCase(scope)) {
                teamId = null;
                ownerUserId = actor.getUserId();
            } else {
                teamId = actor.getTeamId();
            }
        } else if (ownerUserId != null) {
            userRepository.findById(ownerUserId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        }
        Specification<Contract> specification = contractSpecification(status, from, to, teamId, ownerUserId, normalizedKeyword);
        Page<Contract> contracts = contractRepository.findAll(specification, pageable);
        return new PageResponse<>(
                contracts.getContent().stream().map(contract -> new ContractResponse(contract, revenueCalculator)).toList(),
                contracts.getNumber(),
                contracts.getSize(),
                contracts.getTotalElements(),
                contracts.getTotalPages(),
                contracts.isFirst(),
                contracts.isLast()
        );
    }

    private Specification<Contract> contractSpecification(
            ContractStatus status,
            LocalDate from,
            LocalDate to,
            Long teamId,
            Long ownerUserId,
            String keyword
    ) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }
            if (teamId != null) {
                predicates.add(criteriaBuilder.equal(root.get("team").get("id"), teamId));
            }
            if (ownerUserId != null) {
                predicates.add(criteriaBuilder.equal(root.get("owner").get("id"), ownerUserId));
            }
            if (from != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("closedDate"), from));
            }
            if (to != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("closedDate"), to));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + escapeLike(keyword.toLowerCase()) + "%";
                var owner = root.join("owner", JoinType.LEFT);
                var team = root.join("team", JoinType.LEFT);
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("address")), pattern, '\\'),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("source")), pattern, '\\'),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("customerSupport")), pattern, '\\'),
                        criteriaBuilder.like(criteriaBuilder.lower(owner.get("fullName")), pattern, '\\'),
                        criteriaBuilder.like(criteriaBuilder.lower(owner.get("username")), pattern, '\\'),
                        criteriaBuilder.like(criteriaBuilder.lower(team.get("name")), pattern, '\\')
                ));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Transactional(readOnly = true)
    public ContractResponse get(CurrentUser actor, Long contractId) {
        Contract contract = findContract(contractId);
        assertCanRead(actor, contract);
        return new ContractResponse(contract, revenueCalculator);
    }

    @Transactional(readOnly = true)
    public PageResponse<ContractOwnerOptionResponse> listContractOwnerOptions(CurrentUser actor, String keyword, int page, int size) {
        Long teamId = null;
        Long ownerUserId = null;
        if (actor.getRole() == UserRole.LEADER) {
            if (actor.getTeamId() == null) {
                throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
            }
            teamId = actor.getTeamId();
        } else if (actor.getRole() == UserRole.USER) {
            ownerUserId = actor.getUserId();
        } else if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }

        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalizedKeyword != null && normalizedKeyword.length() > 100) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        Page<UserAccount> owners = userRepository.findContractOwnerOptions(
                UserStatus.ACTIVE,
                List.of(UserRole.USER, UserRole.LEADER),
                UserRole.ADMIN,
                teamId,
                ownerUserId,
                normalizedKeyword,
                pageable
        );
        return new PageResponse<>(
                owners.getContent().stream().map(ContractOwnerOptionResponse::new).toList(),
                owners.getNumber(), owners.getSize(), owners.getTotalElements(), owners.getTotalPages(),
                owners.isFirst(), owners.isLast()
        );
    }

    @Transactional
    public ContractResponse create(CurrentUser actor, ContractRequest request) {
        Long ownerId = actor.getRole() == UserRole.USER ? actor.getUserId() : request.getOwnerUserId();
        if (ownerId == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        UserAccount owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        assertCanManageOwner(actor, owner);
        assertEligibleContractOwnerRole(owner);
        validateMoney(request, null);
        Team team = owner.getTeam();
        if (team == null || owner.getStatus() != com.service.teammanagementv2.user.domain.UserStatus.ACTIVE
                || !"ACTIVE".equals(team.getStatus())) {
            throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        }
        UserAccount creator = userRepository.findById(actor.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        Contract contract = new Contract(
                owner,
                team,
                creator,
                request.getAddress().trim(),
                request.getClosedDate(),
                request.getCleanDate(),
                request.getRoomPrice(),
                request.getDepositType(),
                request.getDeposit(),
                request.getContractDuration(),
                request.getSource(),
                request.getCustomerSupport(),
                request.getCommission(),
                request.getDiscountAmount()
        );
        contract.updateNote(request.getNote());
        Contract saved = contractRepository.saveAndFlush(contract);
        auditService.record(actor.getUserId(), "CREATE", "CONTRACT", saved.getId(), null, null, null, null, null);
        return new ContractResponse(saved, revenueCalculator);
    }

    @Transactional
    public ContractResponse cancel(CurrentUser actor, Long contractId, Long expectedVersion) {
        Contract contract = findContract(contractId);
        assertCanManageContract(actor, contract);
        if (expectedVersion == null || !expectedVersion.equals(contract.getVersion())) {
            throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        }
        if (contract.getStatus() == ContractStatus.ACTIVE) {
            UserAccount canceller = userRepository.findById(actor.getUserId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
            contract.cancel(canceller, Instant.now());
            contractRepository.flush();
            auditService.record(actor.getUserId(), "CANCEL", "CONTRACT", contractId, null, null, null, null, null);
        }
        return new ContractResponse(contract, revenueCalculator);
    }

    @Transactional
    public ContractResponse update(CurrentUser actor, Long contractId, ContractRequest request) {
        Contract contract = findContract(contractId);
        assertCanManageContract(actor, contract);
        if (request.getExpectedVersion() == null || !request.getExpectedVersion().equals(contract.getVersion())) {
            throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        }
        if (contract.getStatus() == ContractStatus.CANCELLED) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        validateMoney(request, contract);
        UserAccount updater = userRepository.findById(actor.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        UserAccount owner = contract.getOwner();
        boolean ownerChanged = request.getOwnerUserId() != null
                && !request.getOwnerUserId().equals(contract.getOwner().getId());
        if (actor.getRole() != UserRole.USER && ownerChanged) {
            owner = userRepository.findById(request.getOwnerUserId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
            assertCanManageOwner(actor, owner);
            assertEligibleContractOwnerRole(owner);
            if (contract.getClosedDate() != null && !owner.getId().equals(contract.getOwner().getId())) {
                throw new BusinessException(ErrorCode.CONTRACT_OWNER_LOCKED_AFTER_CLOSE);
            }
        }
        if (owner.getTeam() == null) {
            throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        }
        if (ownerChanged && (owner.getStatus() != com.service.teammanagementv2.user.domain.UserStatus.ACTIVE
                || !"ACTIVE".equals(owner.getTeam().getStatus()))) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        Team contractTeam = owner.getId().equals(contract.getOwner().getId()) ? contract.getTeam() : owner.getTeam();
        contract.updateDetails(
                owner,
                contractTeam,
                updater,
                request.getAddress().trim(),
                request.getClosedDate(),
                request.getCleanDate(),
                request.getRoomPrice(),
                request.getDepositType(),
                request.getDeposit(),
                request.getContractDuration(),
                request.getSource(),
                request.getCustomerSupport(),
                request.getCommission(),
                request.getDiscountAmount()
        );
        if (request.getNote() != null) {
            contract.updateNote(request.getNote(), updater);
        }
        auditService.record(actor.getUserId(), "UPDATE", "CONTRACT", contractId, null, null, null, null, null);
        contractRepository.flush();
        return new ContractResponse(contract, revenueCalculator);
    }

    @Transactional
    public ContractResponse updateCommissionCollection(CurrentUser actor, Long contractId,
                                                        ContractCommissionCollectionRequest request) {
        Contract contract = findContract(contractId);
        assertCanManageContract(actor, contract);
        if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (contract.getStatus() != ContractStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        assertExpectedVersion(request.getExpectedVersion(), contract.getVersion());
        boolean collected = Boolean.TRUE.equals(request.getCollected());
        if (contract.isCommissionCollected() == collected) {
            return new ContractResponse(contract, revenueCalculator);
        }

        boolean wasCollected = contract.isCommissionCollected();
        UserAccount updater = userRepository.findById(actor.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        contract.updateCommissionCollection(collected, updater, Instant.now());
        contractRepository.flush();
        auditService.record(actor.getUserId(), "COMMISSION_COLLECTION_CHANGE", "CONTRACT", contractId,
                Map.of("commissionCollected", wasCollected),
                Map.of("commissionCollected", collected), null, null, null);
        return new ContractResponse(contract, revenueCalculator);
    }

    @Transactional
    public ContractResponse updateNote(CurrentUser actor, Long contractId, ContractNoteRequest request) {
        Contract contract = findContract(contractId);
        assertCanManageContract(actor, contract);
        assertExpectedVersion(request.getExpectedVersion(), contract.getVersion());
        String oldNote = contract.getNote();
        String nextNote = request.getNote().isBlank() ? null : request.getNote().trim();
        if (java.util.Objects.equals(oldNote, nextNote)) {
            return new ContractResponse(contract, revenueCalculator);
        }

        UserAccount updater = userRepository.findById(actor.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        contract.updateNote(nextNote, updater);
        contractRepository.flush();
        auditService.record(actor.getUserId(), "NOTE_CHANGE", "CONTRACT", contractId,
                Collections.singletonMap("note", oldNote),
                Collections.singletonMap("note", contract.getNote()), null, null, null);
        return new ContractResponse(contract, revenueCalculator);
    }

    @Transactional(readOnly = true)
    public RevenueSummaryResponse revenueSummary(CurrentUser actor, LocalDate from, LocalDate to) {
        LocalDate periodTo = to == null ? LocalDate.now(BUSINESS_ZONE) : to;
        LocalDate periodFrom = from == null ? periodTo.withDayOfMonth(1) : from;
        if (periodFrom.isAfter(periodTo)) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        List<Contract> contracts;
        if (actor.getRole().hasDepartmentAccess()) {
            contracts = contractRepository.findAllByStatusAndClosedDateBetween(
                    ContractStatus.ACTIVE, periodFrom, periodTo
            );
        } else if (actor.getRole() == UserRole.LEADER) {
            contracts = contractRepository.findAllByTeamIdAndStatusAndClosedDateBetween(
                    actor.getTeamId(), ContractStatus.ACTIVE, periodFrom, periodTo
            );
        } else {
            contracts = contractRepository.findAllByOwnerIdAndStatusAndClosedDateBetween(
                    actor.getUserId(), ContractStatus.ACTIVE, periodFrom, periodTo
            );
        }
        BigDecimal totalRevenue = BigDecimal.ZERO.setScale(2);
        BigDecimal leaderShare = BigDecimal.ZERO.setScale(2);
        for (Contract contract : contracts) {
            RevenueCalculator.Breakdown breakdown = revenueCalculator.calculate(
                    contract.getRoomPrice(),
                    contract.getCommission(),
                    contract.getDiscountAmount(),
                    requireRoleSnapshot(contract)
            );
            totalRevenue = totalRevenue.add(breakdown.revenue());
            leaderShare = leaderShare.add(breakdown.leaderShare());
        }
        return new RevenueSummaryResponse(periodFrom, periodTo, contracts.size(), totalRevenue, leaderShare);
    }

    @Transactional(readOnly = true)
    public List<RevenueMemberResponse> revenueByMember(CurrentUser actor, LocalDate from, LocalDate to) {
        if (actor.getRole() == UserRole.USER) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        List<Contract> contracts = revenueContracts(actor, from, to);
        Map<Long, RevenueAccumulator> result = new LinkedHashMap<>();
        for (Contract contract : contracts) {
            RevenueCalculator.Breakdown breakdown = revenueCalculator.calculate(
                    contract.getRoomPrice(), contract.getCommission(), contract.getDiscountAmount(),
                    requireRoleSnapshot(contract));
            result.computeIfAbsent(contract.getOwner().getId(), ignored -> new RevenueAccumulator())
                    .add(breakdown);
        }
        return result.entrySet().stream().map(entry -> new RevenueMemberResponse(entry.getKey(),
                entry.getValue().count, entry.getValue().revenue, entry.getValue().leaderShare)).toList();
    }

    @Transactional(readOnly = true)
    public List<RevenueTeamResponse> revenueByTeam(CurrentUser actor, LocalDate from, LocalDate to) {
        if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        List<Contract> contracts = revenueContracts(actor, from, to);
        Map<Long, RevenueAccumulator> result = new LinkedHashMap<>();
        for (Contract contract : contracts) {
            RevenueCalculator.Breakdown breakdown = revenueCalculator.calculate(
                    contract.getRoomPrice(), contract.getCommission(), contract.getDiscountAmount(),
                    requireRoleSnapshot(contract));
            result.computeIfAbsent(contract.getTeam().getId(), ignored -> new RevenueAccumulator())
                    .add(breakdown);
        }
        return result.entrySet().stream().map(entry -> new RevenueTeamResponse(entry.getKey(),
                entry.getValue().count, entry.getValue().revenue, entry.getValue().leaderShare)).toList();
    }

    private List<Contract> revenueContracts(CurrentUser actor, LocalDate from, LocalDate to) {
        LocalDate periodTo = to == null ? LocalDate.now(BUSINESS_ZONE) : to;
        LocalDate periodFrom = from == null ? periodTo.withDayOfMonth(1) : from;
        if (periodFrom.isAfter(periodTo)) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        if (actor.getRole().hasDepartmentAccess()) {
            return contractRepository.findAllByStatusAndClosedDateBetween(ContractStatus.ACTIVE, periodFrom, periodTo);
        }
        if (actor.getRole() == UserRole.LEADER) {
            return contractRepository.findAllByTeamIdAndStatusAndClosedDateBetween(actor.getTeamId(), ContractStatus.ACTIVE, periodFrom, periodTo);
        }
        return contractRepository.findAllByOwnerIdAndStatusAndClosedDateBetween(actor.getUserId(), ContractStatus.ACTIVE, periodFrom, periodTo);
    }

    private static final class RevenueAccumulator {
        private long count;
        private BigDecimal revenue = BigDecimal.ZERO.setScale(2);
        private BigDecimal leaderShare = BigDecimal.ZERO.setScale(2);

        private void add(RevenueCalculator.Breakdown breakdown) {
            count++;
            revenue = revenue.add(breakdown.revenue());
            leaderShare = leaderShare.add(breakdown.leaderShare());
        }
    }

    private Contract findContract(Long id) {
        return contractRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.CONTRACT_NOT_FOUND));
    }

    private void assertExpectedVersion(Long expectedVersion, Long actualVersion) {
        if (expectedVersion == null || !expectedVersion.equals(actualVersion)) {
            throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        }
    }

    private boolean requireRoleSnapshot(Contract contract) {
        if (contract.getOwnerRoleAtClose() == null && contract.getClosedDate() != null) {
            throw new BusinessException(ErrorCode.CONTRACT_ROLE_SNAPSHOT_MISSING);
        }
        return contract.getOwnerRoleAtClose() != UserRole.LEADER;
    }

    private void assertCanRead(CurrentUser actor, Contract contract) {
        if (actor.getRole().hasDepartmentAccess()) {
            return;
        }
        if (actor.getRole() == UserRole.LEADER
                && actor.getTeamId() != null
                && actor.getTeamId().equals(contract.getTeam().getId())) {
            return;
        }
        if (contract.getOwner().getId().equals(actor.getUserId())) {
            return;
        }
        throw new BusinessException(ErrorCode.CONTRACT_NOT_FOUND);
    }

    private void assertCanManageOwner(CurrentUser actor, UserAccount owner) {
        if (actor.getRole().hasDepartmentAccess()) {
            return;
        }
        if (actor.getRole() == UserRole.LEADER
                && actor.getTeamId() != null
                && owner.getTeam() != null
                && actor.getTeamId().equals(owner.getTeam().getId())) {
            return;
        }
        if (actor.getRole() == UserRole.USER && owner.getId().equals(actor.getUserId())) {
            return;
        }
        throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
    }

    private void assertEligibleContractOwnerRole(UserAccount owner) {
        if (owner.getRole() == UserRole.USER || owner.getRole() == UserRole.LEADER) {
            return;
        }
        Team team = owner.getTeam();
        if (owner.getRole() == UserRole.ADMIN && team != null && team.getLeader() != null
                && owner.getId().equals(team.getLeader().getId())) {
            return;
        }
        throw new BusinessException(ErrorCode.CONTRACT_OWNER_NOT_ELIGIBLE);
    }

    private void assertCanManageContract(CurrentUser actor, Contract contract) {
        if (actor.getRole().hasDepartmentAccess()) {
            return;
        }
        if (actor.getRole() == UserRole.LEADER
                && actor.getTeamId() != null
                && contract.getTeam() != null
                && actor.getTeamId().equals(contract.getTeam().getId())) {
            return;
        }
        if (actor.getRole() == UserRole.USER && contract.getOwner().getId().equals(actor.getUserId())) {
            return;
        }
        throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
    }

    private void validateMoney(ContractRequest request, Contract existing) {
        if (request.getDiscountAmount() == null || request.getDiscountAmount().signum() < 0) {
            throw new BusinessException(ErrorCode.CONTRACT_INVALID_DISCOUNT);
        }
        boolean unchangedLegacyDeposit = existing != null
                && request.getDepositType() == existing.getDepositType()
                && request.getDeposit() != null && request.getDeposit().compareTo(existing.getDeposit()) == 0;
        boolean supportedDeposit = request.getDepositType() == DepositType.MONTH && request.getDeposit() != null
                && (request.getDeposit().compareTo(BigDecimal.ONE) == 0
                    || request.getDeposit().compareTo(new BigDecimal("1.5")) == 0);
        if (!supportedDeposit && !unchangedLegacyDeposit) {
            throw new BusinessException(ErrorCode.CONTRACT_INVALID_MONTH_DEPOSIT);
        }
    }

    private Sort parseSort(String rawSort) {
        String value = rawSort == null || rawSort.isBlank() ? "closedDate,desc" : rawSort.trim();
        String[] parts = value.split(",", 2);
        String property = parts[0];
        if (!List.of("closedDate", "createdAt", "roomPrice", "commission", "discountAmount").contains(property)) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        Sort.Direction direction = parts.length == 2 && "asc".equalsIgnoreCase(parts[1])
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        return Sort.by(direction, property)
                .and(Sort.by(Sort.Direction.ASC, "id"));
    }
}
