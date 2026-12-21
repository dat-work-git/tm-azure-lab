package com.service.teammanagementv2.dailyreport.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.api.PageResponse;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.dailyreport.domain.DailyReport;
import com.service.teammanagementv2.dailyreport.dto.DailyReportCurrentResponse;
import com.service.teammanagementv2.dailyreport.dto.DailyReportOverviewResponse;
import com.service.teammanagementv2.dailyreport.dto.DailyReportResponse;
import com.service.teammanagementv2.dailyreport.dto.DailyReportSaveRequest;
import com.service.teammanagementv2.dailyreport.dto.DailyReportSubmissionResponse;
import com.service.teammanagementv2.dailyreport.repository.DailyReportRepository;
import com.service.teammanagementv2.notification.service.NotificationService;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class DailyReportService {

    private static final List<UserRole> REPORTING_ROLES = List.of(UserRole.LEADER, UserRole.USER);

    private final DailyReportRepository reportRepository;
    private final UserAccountRepository userRepository;
    private final TeamRepository teamRepository;
    private final DailyReportWindowPolicy windowPolicy;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public DailyReportService(DailyReportRepository reportRepository, UserAccountRepository userRepository,
                              TeamRepository teamRepository, DailyReportWindowPolicy windowPolicy,
                              AuditService auditService, NotificationService notificationService) {
        this.reportRepository = reportRepository;
        this.userRepository = userRepository;
        this.teamRepository = teamRepository;
        this.windowPolicy = windowPolicy;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    public DailyReportCurrentResponse getCurrent(CurrentUser actor) {
        assertEligible(actor);
        DailyReportWindowPolicy.Window window = windowPolicy.current();
        DailyReportResponse report = reportRepository.findByUserIdAndReportDate(actor.getUserId(), window.getReportDate())
                .map(DailyReportResponse::new)
                .orElse(null);
        return new DailyReportCurrentResponse(window.getReportDate(), window.getServerNow(), window.getOpensAt(),
                window.getClosesAt(), window.isCanEdit(), report);
    }

    @Transactional
    public DailyReportResponse saveCurrent(CurrentUser actor, DailyReportSaveRequest request) {
        assertEligible(actor);
        DailyReportWindowPolicy.Window window = windowPolicy.current();
        if (!window.isCanEdit()) {
            throw new BusinessException(ErrorCode.REPORT_WINDOW_CLOSED);
        }
        UserAccount user = userRepository.findByIdWithTeam(actor.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_UNAUTHORIZED));
        if (user.getTeam() == null || user.getTeam().getStatus() == null
                || !"ACTIVE".equals(user.getTeam().getStatus())) {
            throw new BusinessException(ErrorCode.REPORT_NOT_ELIGIBLE);
        }
        DailyReport report = reportRepository.findByUserIdAndReportDate(user.getId(), window.getReportDate()).orElse(null);
        boolean creating = report == null;
        if (report == null) {
            if (request.getExpectedVersion() != null) {
                throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
            }
            report = new DailyReport(user, user.getTeam(), window.getReportDate());
        } else if (request.getExpectedVersion() == null || !request.getExpectedVersion().equals(report.getVersion())) {
            throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        }
        report.updateCounts(request.getSpamCount(), request.getSpamCommentCount(), request.getPostCount(),
                request.getInteractionCount(), request.getAppointmentCount(), request.getClosedCount());
        try {
            report = reportRepository.saveAndFlush(report);
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        }
        auditService.record(actor.getUserId(), creating ? "CREATE" : "UPDATE",
                "DAILY_REPORT", report.getId(), null, null, null, null, null);
        notificationService.resolveDailyReportReminder(user.getId(), window.getReportDate());
        return new DailyReportResponse(report);
    }

    public PageResponse<DailyReportResponse> list(CurrentUser actor, LocalDate from, LocalDate to,
                                                  Long requestedTeamId, Long requestedUserId,
                                                  int page, int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        Long teamId = requestedTeamId;
        Long userId = requestedUserId;
        if (actor.getRole() == UserRole.USER) {
            if ((teamId != null && !teamId.equals(actor.getTeamId()))
                    || (userId != null && !userId.equals(actor.getUserId()))) {
                throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
            }
            teamId = null;
            userId = actor.getUserId();
        } else if (actor.getRole() == UserRole.LEADER) {
            if (actor.getTeamId() == null || (teamId != null && !teamId.equals(actor.getTeamId()))) {
                throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
            }
            teamId = actor.getTeamId();
        } else if (teamId != null && !teamRepository.existsById(teamId)) {
            throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        }
        if (userId != null) {
            UserAccount targetUser = userRepository.findByIdWithTeam(userId).orElse(null);
            if (actor.getRole() == UserRole.LEADER) {
                if (targetUser == null || targetUser.getTeam() == null
                        || !teamId.equals(targetUser.getTeam().getId())) {
                    throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
                }
            } else if (targetUser == null) {
                throw new BusinessException(ErrorCode.USER_NOT_FOUND);
            }
        }

        final Long filterTeamId = teamId;
        final Long filterUserId = userId;
        Specification<DailyReport> specification = (root, query, cb) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            if (from != null) predicates.add(cb.greaterThanOrEqualTo(root.get("reportDate"), from));
            if (to != null) predicates.add(cb.lessThanOrEqualTo(root.get("reportDate"), to));
            if (filterTeamId != null) predicates.add(cb.equal(root.get("team").get("id"), filterTeamId));
            if (filterUserId != null) predicates.add(cb.equal(root.get("user").get("id"), filterUserId));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        Page<DailyReport> reports = reportRepository.findAll(specification,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                        Sort.by(Sort.Order.desc("reportDate"), Sort.Order.desc("id"))));
        return new PageResponse<>(reports.getContent().stream().map(DailyReportResponse::new).toList(),
                reports.getNumber(), reports.getSize(), reports.getTotalElements(), reports.getTotalPages(),
                reports.isFirst(), reports.isLast());
    }

    public List<DailyReportResponse> export(CurrentUser actor, LocalDate from, LocalDate to,
                                             Long requestedTeamId, Long requestedUserId) {
        if (from == null || to == null || from.isAfter(to) || from.plusDays(90).isBefore(to)) {
            throw new BusinessException(ErrorCode.REPORT_EXPORT_LIMIT);
        }
        PageResponse<DailyReportResponse> first = list(actor, from, to, requestedTeamId, requestedUserId, 0, 100);
        if (first.getTotalElements() > 5000) throw new BusinessException(ErrorCode.REPORT_EXPORT_LIMIT);
        java.util.ArrayList<DailyReportResponse> all = new java.util.ArrayList<>(first.getContent());
        for (int page = 1; page < first.getTotalPages(); page++) {
            all.addAll(list(actor, from, to, requestedTeamId, requestedUserId, page, 100).getContent());
        }
        return List.copyOf(all);
    }

    public DailyReportResponse get(CurrentUser actor, Long id) {
        DailyReport report = reportRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_NOT_FOUND));
        if (!canRead(actor, report)) {
            throw new BusinessException(ErrorCode.REPORT_NOT_FOUND);
        }
        return new DailyReportResponse(report);
    }

    public DailyReportOverviewResponse overviewToday(CurrentUser actor, Long requestedTeamId) {
        Long teamId = resolveManagerTeamScope(actor, requestedTeamId);
        LocalDate today = windowPolicy.businessDate();
        List<UserAccount> eligible = userRepository.findEligibleReportUsers(UserStatus.ACTIVE, REPORTING_ROLES, teamId);
        List<Long> ids = eligible.stream().map(UserAccount::getId).toList();
        List<DailyReport> reports = ids.isEmpty() ? List.of()
                : reportRepository.findByUserIdInAndReportDate(ids, today);
        if (teamId != null) {
            reports = reports.stream()
                    .filter(report -> teamId.equals(report.getTeam().getId()))
                    .toList();
        }
        long[] totals = new long[6];
        reports.forEach(report -> {
            totals[0] += report.getSpamCount();
            totals[1] += report.getSpamCommentCount();
            totals[2] += report.getPostCount();
            totals[3] += report.getInteractionCount();
            totals[4] += report.getAppointmentCount();
            totals[5] += report.getClosedCount();
        });
        return new DailyReportOverviewResponse(today, teamId, eligible.size(), reports.size(),
                totals[0], totals[1], totals[2], totals[3], totals[4], totals[5]);
    }

    public PageResponse<DailyReportSubmissionResponse> submissionsToday(CurrentUser actor, Long requestedTeamId,
                                                                          int page, int size) {
        Long teamId = resolveManagerTeamScope(actor, requestedTeamId);
        LocalDate today = windowPolicy.businessDate();
        Page<UserAccount> users = userRepository.findEligibleReportUsers(UserStatus.ACTIVE, REPORTING_ROLES,
                teamId, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        List<Long> userIds = users.getContent().stream().map(UserAccount::getId).toList();
        Map<Long, DailyReport> reportsByUser = new HashMap<>();
        if (!userIds.isEmpty()) {
            reportRepository.findByUserIdInAndReportDate(userIds, today)
                    .stream()
                    .filter(report -> teamId == null || teamId.equals(report.getTeam().getId()))
                    .forEach(report -> reportsByUser.put(report.getUser().getId(), report));
        }
        List<DailyReportSubmissionResponse> content = users.getContent().stream()
                .map(user -> new DailyReportSubmissionResponse(user, reportsByUser.get(user.getId()))).toList();
        return new PageResponse<>(content, users.getNumber(), users.getSize(), users.getTotalElements(),
                users.getTotalPages(), users.isFirst(), users.isLast());
    }

    private Long resolveManagerTeamScope(CurrentUser actor, Long requestedTeamId) {
        if (actor.getRole() == UserRole.USER) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (actor.getRole() == UserRole.LEADER) {
            if (actor.getTeamId() == null || (requestedTeamId != null && !requestedTeamId.equals(actor.getTeamId()))) {
                throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
            }
            return actor.getTeamId();
        }
        if (requestedTeamId != null && !teamRepository.existsById(requestedTeamId)) {
            throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        }
        return requestedTeamId;
    }

    private boolean canRead(CurrentUser actor, DailyReport report) {
        if (actor.getRole().hasDepartmentAccess()) return true;
        if (actor.getRole() == UserRole.LEADER) return actor.getTeamId() != null
                && actor.getTeamId().equals(report.getTeam().getId());
        return actor.getRole() == UserRole.USER && actor.getUserId().equals(report.getUser().getId());
    }

    private void assertEligible(CurrentUser actor) {
        if ((actor.getRole() != UserRole.USER && actor.getRole() != UserRole.LEADER) || actor.getTeamId() == null) {
            throw new BusinessException(ErrorCode.REPORT_NOT_ELIGIBLE);
        }
    }
}
