package com.service.teammanagementv2.payroll.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.api.PageResponse;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import com.service.teammanagementv2.payroll.domain.PayrollPolicy;
import com.service.teammanagementv2.payroll.dto.PayrollDtos;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

@Service
public class PayrollService {
    private static final String RULE_SET = "IFD_PAYROLL_V1";
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private final JdbcTemplate jdbc;
    private final RevenueCalculator revenueCalculator;
    private final PayrollCalculator payrollCalculator;
    private final AuditService auditService;
    private final Clock clock;

    public PayrollService(JdbcTemplate jdbc, RevenueCalculator revenueCalculator,
                          PayrollCalculator payrollCalculator, AuditService auditService, Clock clock) {
        this.jdbc = jdbc; this.revenueCalculator = revenueCalculator; this.payrollCalculator = payrollCalculator;
        this.auditService = auditService; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PayrollDtos.CurrentPeriodResponse currentPeriod() {
        LocalDate start = PayrollPeriodPolicy.startFor(LocalDate.now(clock.withZone(PayrollPeriodPolicy.BUSINESS_ZONE)));
        Long id = jdbc.query("SELECT id FROM app.payroll_periods WHERE period_start = ?", rs -> rs.next() ? rs.getLong(1) : null, start);
        return new PayrollDtos.CurrentPeriodResponse(id, start, PayrollPeriodPolicy.endExclusive(start));
    }

    @Transactional(readOnly = true)
    public List<PayrollDtos.PeriodResponse> listPeriods(CurrentUser actor) {
        if (isAdmin(actor)) {
            return jdbc.query("""
                    SELECT p.id,p.period_start,p.period_end_exclusive,p.version,p.configuration_revision,p.current_run_id,
                           r.revision,r.calculated_at,r.configuration_revision AS run_configuration_revision,p.automatically_saved_at
                    FROM app.payroll_periods p LEFT JOIN app.payroll_calculation_runs r ON r.id=p.current_run_id
                    ORDER BY p.period_start DESC
                    """, this::periodRow);
        }
        Object[] args = actor.getRole() == UserRole.LEADER
                ? new Object[]{actor.getTeamId(), actor.getUserId()} : new Object[]{actor.getUserId()};
        return jdbc.query(periodListQuery(actor.getRole()), this::periodRow, args);
    }

    static String periodListQuery(UserRole role) {
        String scope = role == UserRole.LEADER
                ? "(i.team_id_snapshot = ? OR i.user_id = ?)" : "i.user_id = ?";
        return """
                SELECT DISTINCT p.id,p.period_start,p.period_end_exclusive,p.version,p.configuration_revision,p.current_run_id,
                       r.revision,r.calculated_at,r.configuration_revision AS run_configuration_revision,p.automatically_saved_at
                FROM app.payroll_periods p LEFT JOIN app.payroll_calculation_runs r ON r.id=p.current_run_id
                JOIN (
                    SELECT period_id,user_id,team_id_snapshot FROM app.payroll_period_members
                    UNION
                    SELECT r.period_id,i.user_id,i.team_id_snapshot FROM app.payroll_items i
                    JOIN app.payroll_calculation_runs r ON r.id=i.run_id
                ) i ON i.period_id=p.id
                """.stripTrailing() + " WHERE " + scope + " ORDER BY p.period_start DESC";
    }

    @Transactional
    public PayrollDtos.PeriodResponse createPeriod(CurrentUser actor, LocalDate start) {
        requireAdmin(actor);
        if (start == null || start.getDayOfMonth() != 6) throw new BusinessException(ErrorCode.PAYROLL_PERIOD_INVALID);
        return initializePeriod(actor.getUserId(), start, true);
    }

    @Transactional
    public PayrollDtos.PeriodResponse ensureCurrentPeriod(CurrentUser actor) {
        requireAdmin(actor);
        LocalDate start = PayrollPeriodPolicy.startFor(LocalDate.now(clock.withZone(PayrollPeriodPolicy.BUSINESS_ZONE)));
        return initializePeriod(actor.getUserId(), start, false);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void ensureAutomaticCurrentPeriod() {
        initializePeriod(null, PayrollPeriodPolicy.startFor(LocalDate.now(clock.withZone(PayrollPeriodPolicy.BUSINESS_ZONE))), false);
    }

    private PayrollDtos.PeriodResponse initializePeriod(Long actorId, LocalDate start, boolean rejectExisting) {
        LocalDate end = PayrollPeriodPolicy.endExclusive(start);
        Long id = jdbc.query("""
                INSERT INTO app.payroll_periods(period_start,period_end_exclusive,created_by,updated_by)
                VALUES(?,?,?,?) ON CONFLICT(period_start) DO NOTHING RETURNING id
                """, rs -> rs.next() ? rs.getLong(1) : null,
                start, end, actorId, actorId);
        if (id == null) {
            if (rejectExisting) throw new BusinessException(ErrorCode.PAYROLL_PERIOD_EXISTS);
            Long existing = jdbc.queryForObject("SELECT id FROM app.payroll_periods WHERE period_start=?", Long.class, start);
            return getPeriod(existing);
        }
        insertEligibleMembers(id, start, end, actorId);
        auditService.record(actorId, "CREATE", "PAYROLL_PERIOD", id, null, null, null, null, null);
        return getPeriod(id);
    }

    private int insertEligibleMembers(Long periodId, LocalDate start, LocalDate end, Long actorId) {
        List<Map<String,Object>> people = jdbc.queryForList("""
                SELECT u.id,u.username,u.full_name,u.role,u.team_id,t.name AS team_name,
                       previous.policy,previous.base_salary_input,previous.included,previous.note
                FROM app.users u LEFT JOIN app.teams t ON t.id=u.team_id
                LEFT JOIN LATERAL (
                    SELECT m.policy,m.base_salary_input,m.included,m.note
                    FROM app.payroll_period_members m JOIN app.payroll_periods p ON p.id=m.period_id
                    WHERE m.user_id=u.id AND (p.period_start < ?
                        OR p.period_start = (?::date + INTERVAL '4 days')::date)
                    ORDER BY date_trunc('month',p.period_start) DESC,
                             (EXTRACT(DAY FROM p.period_start)=6) DESC, p.period_start DESC LIMIT 1
                ) previous ON TRUE
                WHERE u.role <> 'DIRECTOR'
                  AND ((u.status='ACTIVE' AND u.role IN ('USER','LEADER','ADMIN','SYSTEM_ADMIN')) OR EXISTS (
                    SELECT 1 FROM app.contracts c WHERE c.owner_user_id=u.id
                      AND c.closed_date >= ? AND c.closed_date < ?))
                  AND NOT EXISTS (SELECT 1 FROM app.payroll_period_members existing
                                  WHERE existing.period_id=? AND existing.user_id=u.id)
                ORDER BY u.id
                """, start, start, start, end, periodId);
        int added = 0;
        for (Map<String,Object> person : people) {
            added += insertMember(periodId, ((Number) person.get("id")).longValue(), person, actorId);
        }
        return added;
    }

    @Transactional(readOnly = true)
    public PayrollDtos.ConfigurationResponse configuration(CurrentUser actor, Long periodId) {
        requireAdmin(actor);
        PayrollDtos.PeriodResponse period = getPeriod(periodId);
        List<PayrollDtos.MemberResponse> members = jdbc.query("""
                SELECT m.id,m.user_id,m.username_snapshot,m.full_name_snapshot,m.team_id_snapshot,m.team_name_snapshot,
                       m.role_snapshot,m.policy,m.base_salary_input,m.included,m.note
                FROM app.payroll_period_members m JOIN app.users u ON u.id=m.user_id
                WHERE m.period_id=? AND u.role <> 'DIRECTOR'
                ORDER BY m.role_snapshot,m.team_name_snapshot,m.full_name_snapshot
                """, (rs, rowNum) -> memberRow(rs, rowNum), periodId);
        return new PayrollDtos.ConfigurationResponse(period, members);
    }

    @Transactional
    public PayrollDtos.ConfigurationResponse synchronizeMembers(CurrentUser actor, Long periodId, Long expectedVersion) {
        requireAdmin(actor);
        Map<String,Object> period = lockAndCheckVersion(periodId, expectedVersion);
        LocalDate start = asLocalDate(period.get("period_start"));
        LocalDate end = asLocalDate(period.get("period_end_exclusive"));
        int added = insertEligibleMembers(periodId, start, end, actor.getUserId());
        if (added > 0) {
            bumpConfiguration(periodId, actor.getUserId());
            auditService.record(actor.getUserId(), "SYNCHRONIZE_ROSTER", "PAYROLL_PERIOD", periodId, null, null, null, null, null);
        }
        return configuration(actor, periodId);
    }

    @Transactional
    public PayrollDtos.ConfigurationResponse updateMember(CurrentUser actor, Long periodId, Long userId,
                                                            PayrollDtos.MemberUpdateRequest request) {
        requireAdmin(actor);
        lockAndCheckVersion(periodId, request.getExpectedVersion());
        PayrollPolicy policy = null;
        if (request.getPolicy() != null && !request.getPolicy().isBlank()) {
            try { policy = PayrollPolicy.valueOf(request.getPolicy().trim().toUpperCase()); }
            catch (IllegalArgumentException ex) { throw new BusinessException(ErrorCode.PAYROLL_POLICY_INVALID); }
        }
        if (request.isIncluded() && policy == null) throw new BusinessException(ErrorCode.PAYROLL_POLICY_INVALID);
        Map<String,Object> user = queryUser(userId);
        String role = String.valueOf(user.get("role"));
        if (UserRole.DIRECTOR.name().equals(role)) throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        BigDecimal base = parseMoney(request.getBaseSalaryInput(), request.isIncluded() && policy != null && policy.requiresBaseSalary());
        if ((policy == null || !policy.requiresBaseSalary()) && base != null) throw new BusinessException(ErrorCode.PAYROLL_POLICY_INVALID);
        Map<String,Object> existing = jdbc.query("SELECT id FROM app.payroll_period_members WHERE period_id=? AND user_id=?",
                rs -> rs.next() ? Map.of("id", rs.getLong(1)) : null, periodId, userId);
        if (existing == null) insertMember(periodId, userId, user, actor.getUserId());
        jdbc.update("""
                UPDATE app.payroll_period_members SET policy=?,base_salary_input=?,included=?,note=?,updated_by=?,
                    role_snapshot=?,team_id_snapshot=?,team_name_snapshot=?,username_snapshot=?,full_name_snapshot=?,
                    version=version+1,updated_at=CURRENT_TIMESTAMP WHERE period_id=? AND user_id=?
                """, policy == null ? null : policy.name(), base, request.isIncluded(), cleanNote(request.getNote()), actor.getUserId(), role,
                user.get("team_id"), user.get("team_name"), user.get("username"), user.get("full_name"), periodId, userId);
        bumpConfiguration(periodId, actor.getUserId());
        auditService.record(actor.getUserId(), "UPDATE", "PAYROLL_PERIOD_MEMBER", userId, null, null, null, null, null);
        return configuration(actor, periodId);
    }

    @Transactional
    public PayrollDtos.ConfigurationResponse copyConfiguration(CurrentUser actor, Long targetPeriodId,
                                                                 PayrollDtos.CopyConfigurationRequest request) {
        requireAdmin(actor);
        if (!request.isConfirmed() || request.getSourcePeriodId() == null || request.getSourcePeriodId().equals(targetPeriodId)) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        lockAndCheckVersion(targetPeriodId, request.getExpectedVersion());
        requirePeriod(request.getSourcePeriodId());
        jdbc.update("""
                INSERT INTO app.payroll_period_members(period_id,user_id,team_id_snapshot,team_name_snapshot,username_snapshot,
                    full_name_snapshot,role_snapshot,policy,base_salary_input,included,note,updated_by)
                SELECT ?,target.user_id,target.team_id_snapshot,target.team_name_snapshot,target.username_snapshot,
                    target.full_name_snapshot,target.role_snapshot,
                    source.policy,
                    CASE WHEN source.policy IN ('BASE_PLUS_30','BASE_PLUS_25')
                         THEN source.base_salary_input ELSE NULL END,
                    source.included,
                    source.note,?
                FROM app.payroll_period_members target
                JOIN app.users target_user ON target_user.id=target.user_id
                JOIN app.payroll_period_members source ON source.user_id=target.user_id AND source.period_id=?
                WHERE target.period_id=? AND target_user.role <> 'DIRECTOR'
                ON CONFLICT(period_id,user_id) DO UPDATE SET team_id_snapshot=EXCLUDED.team_id_snapshot,
                    team_name_snapshot=EXCLUDED.team_name_snapshot,username_snapshot=EXCLUDED.username_snapshot,
                    full_name_snapshot=EXCLUDED.full_name_snapshot,role_snapshot=EXCLUDED.role_snapshot,
                    policy=EXCLUDED.policy,base_salary_input=EXCLUDED.base_salary_input,included=EXCLUDED.included,
                    note=EXCLUDED.note,updated_by=EXCLUDED.updated_by,version=app.payroll_period_members.version+1,
                    updated_at=CURRENT_TIMESTAMP
                """, targetPeriodId, actor.getUserId(), request.getSourcePeriodId(), targetPeriodId);
        bumpConfiguration(targetPeriodId, actor.getUserId());
        auditService.record(actor.getUserId(), "COPY_CONFIGURATION", "PAYROLL_PERIOD", targetPeriodId, null, null, null, null, null);
        return configuration(actor, targetPeriodId);
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public PayrollDtos.RunResponse calculate(CurrentUser actor, Long periodId, Long expectedVersion) {
        requireAdmin(actor);
        Map<String,Object> period = lockAndCheckVersion(periodId, expectedVersion);
        return saveCalculation(periodId, period, actor.getUserId());
    }

    @Transactional(readOnly = true)
    public List<Long> periodsDueForAutomaticSave() {
        return jdbc.queryForList("SELECT id FROM app.payroll_periods WHERE EXTRACT(DAY FROM period_start)=6 AND period_end_exclusive<=? AND automatically_saved_at IS NULL ORDER BY period_start LIMIT 100",
                Long.class, LocalDate.now(clock.withZone(PayrollPeriodPolicy.BUSINESS_ZONE)));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.REPEATABLE_READ)
    public boolean saveAutomatically(Long periodId) {
        Map<String,Object> period = jdbc.queryForMap("SELECT * FROM app.payroll_periods WHERE id=? FOR UPDATE", periodId);
        LocalDate today = LocalDate.now(clock.withZone(PayrollPeriodPolicy.BUSINESS_ZONE));
        if (asLocalDate(period.get("period_start")).getDayOfMonth() != 6
                || period.get("automatically_saved_at") != null || asLocalDate(period.get("period_end_exclusive")).isAfter(today)) return false;
        saveCalculation(periodId, period, null);
        jdbc.update("UPDATE app.payroll_periods SET automatically_saved_at=? WHERE id=?", java.sql.Timestamp.from(clock.instant()), periodId);
        return true;
    }

    private Calculation compute(Long periodId, Map<String,Object> period) {
        LocalDate start = asLocalDate(period.get("period_start"));
        LocalDate end = asLocalDate(period.get("period_end_exclusive"));
        long configRevision = ((Number) period.get("configuration_revision")).longValue();
        List<Map<String,Object>> members = jdbc.queryForList("""
                SELECT m.* FROM app.payroll_period_members m JOIN app.users u ON u.id=m.user_id
                WHERE m.period_id=? AND u.role <> 'DIRECTOR' ORDER BY m.user_id
                """, periodId);
        List<Map<String,Object>> contracts = jdbc.queryForList("""
                SELECT c.id,c.version,c.owner_user_id,u.full_name AS owner_name,u.role AS owner_current_role,c.team_id,t.name AS team_name,
                    c.owner_role_at_close,c.address,c.closed_date,c.status,c.room_price,c.commission,c.discount_amount
                FROM app.contracts c JOIN app.users u ON u.id=c.owner_user_id JOIN app.teams t ON t.id=c.team_id
                WHERE c.status='ACTIVE' AND c.closed_date>=? AND c.closed_date<? ORDER BY c.id
                """, start, end);
        Map<Long, PayrollDtos.MemberResponse> memberMap = new java.util.LinkedHashMap<>();
        ErrorCode problem = null;
        for (Map<String,Object> member : members) {
            Long userId = ((Number) member.get("user_id")).longValue();
            String policyName = (String) member.get("policy");
            if (Boolean.TRUE.equals(member.get("included")) && (policyName == null || policyName.isBlank())) {
                problem = ErrorCode.PAYROLL_CONFIG_INCOMPLETE;
            }
            memberMap.put(userId, memberRow(member));
        }
        Map<Long, BigDecimal> revenueByUser = new java.util.HashMap<>();
        Map<Long, Long> dealsByUser = new java.util.HashMap<>();
        Map<Long, BigDecimal> revenueByTeam = new java.util.HashMap<>();
        Map<String, BigDecimal> teamOwnerRevenue = new java.util.HashMap<>();
        BigDecimal departmentRevenue = ZERO;
        StringBuilder canonical = new StringBuilder("IFD_PAYROLL_V1|").append(start).append('|').append(configRevision);
        for (Map<String,Object> contract : contracts) {
            Long ownerId = ((Number) contract.get("owner_user_id")).longValue();
            Long teamId = ((Number) contract.get("team_id")).longValue();
            BigDecimal amount = revenueCalculator.calculate((BigDecimal) contract.get("room_price"),
                    (BigDecimal) contract.get("commission"), (BigDecimal) contract.get("discount_amount"), false).revenue();
            revenueByUser.merge(ownerId, amount, BigDecimal::add);
            dealsByUser.merge(ownerId, 1L, Long::sum);
            revenueByTeam.merge(teamId, amount, BigDecimal::add);
            teamOwnerRevenue.merge(teamId + ":" + ownerId, amount, BigDecimal::add);
            departmentRevenue = departmentRevenue.add(amount);
            canonical.append('|').append(contract.get("id")).append(':').append(contract.get("version"))
                    .append(':').append(contract.get("owner_user_id")).append(':').append(contract.get("team_id"))
                    .append(':').append(contract.get("closed_date")).append(':').append(contract.get("room_price"))
                    .append(':').append(contract.get("commission")).append(':').append(contract.get("discount_amount"));
            PayrollDtos.MemberResponse member = memberMap.get(ownerId);
            if (member == null || !member.isIncluded() || member.getPolicy() == null) {
                if (!UserRole.DIRECTOR.name().equals(contract.get("owner_current_role"))) {
                    problem = ErrorCode.PAYROLL_CONFIG_INCOMPLETE;
                }
                continue;
            }
            if (member.getTeamId() != null && !Objects.equals(member.getTeamId(), teamId)) {
                problem = ErrorCode.PAYROLL_ASSIGNMENT_AMBIGUOUS;
            }
        }
        long heads = members.stream().filter(m -> Boolean.TRUE.equals(m.get("included"))
                && PayrollPolicy.DEPARTMENT_HEAD.name().equals(m.get("policy"))).count();
        if (heads > 1) problem = ErrorCode.PAYROLL_CONFIG_INCOMPLETE;
        List<Map<String,Object>> included = members.stream().filter(m -> Boolean.TRUE.equals(m.get("included"))).toList();
        if (included.isEmpty()) problem = ErrorCode.PAYROLL_CONFIG_INCOMPLETE;
        for (Map<String,Object> member : included) {
            if (member.get("policy") == null) { problem = ErrorCode.PAYROLL_CONFIG_INCOMPLETE; continue; }
            PayrollPolicy policy;
            try { policy = PayrollPolicy.valueOf(String.valueOf(member.get("policy"))); }
            catch (IllegalArgumentException ex) { problem = ErrorCode.PAYROLL_POLICY_INVALID; continue; }
            if (policy.requiresBaseSalary() && member.get("base_salary_input") == null) {
                problem = ErrorCode.PAYROLL_CONFIG_INCOMPLETE;
            }
            canonical.append("|M:").append(member.get("user_id")).append(':').append(policy).append(':')
                    .append(member.get("base_salary_input")).append(':').append(member.get("team_id_snapshot"));
        }
        departmentRevenue = departmentRevenue.setScale(2, RoundingMode.HALF_UP);
        String fingerprint = sha256(canonical.toString());
        return new Calculation(members, contracts, revenueByUser, dealsByUser, revenueByTeam, teamOwnerRevenue,
                departmentRevenue, fingerprint, problem);
    }

    private PayrollCalculator.Result resultFor(Map<String,Object> member, Calculation calculation) {
        Long userId = ((Number)member.get("user_id")).longValue();
        Long teamId = member.get("team_id_snapshot") == null ? null : ((Number)member.get("team_id_snapshot")).longValue();
        BigDecimal team = teamId == null ? ZERO : calculation.revenueByTeam.getOrDefault(teamId, ZERO);
        BigDecimal ownTeam = teamId == null ? ZERO : calculation.teamOwnerRevenue.getOrDefault(teamId + ":" + userId, ZERO);
        return payrollCalculator.calculate(PayrollPolicy.valueOf((String)member.get("policy")),
                calculation.revenueByUser.getOrDefault(userId, ZERO), calculation.dealsByUser.getOrDefault(userId, 0L),
                team, team.subtract(ownTeam).max(ZERO), calculation.departmentRevenue, (BigDecimal)member.get("base_salary_input"));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PayrollDtos.PreviewResponse preview(CurrentUser actor, Long periodId, int page, int size, Long teamId, Long userId) {
        Map<String,Object> period = requirePeriod(periodId);
        Calculation calculation = compute(periodId, period);
        if (!isAdmin(actor) && calculation.allMembers.stream().noneMatch(member -> canReadMember(actor, member))) {
            throw new BusinessException(ErrorCode.PAYROLL_PERIOD_NOT_FOUND);
        }
        Instant now = clock.instant();
        List<PayrollDtos.ItemResponse> visible = calculation.members.stream().filter(member -> canReadMember(actor, member))
                .filter(this::canCalculate).map(member -> computedItem(actor, member, resultFor(member, calculation), now))
                .sorted(java.util.Comparator.comparing(PayrollDtos.ItemResponse::getFullName)).toList();
        BigDecimal salary = visible.stream().map(item -> new BigDecimal(item.getTotalSalary())).reduce(ZERO, BigDecimal::add);
        List<Map<String,Object>> sources = calculation.contracts.stream().filter(contract -> PayrollAccessPolicy.canReadItem(actor,
                ((Number)contract.get("owner_user_id")).longValue(), ((Number)contract.get("team_id")).longValue())).toList();
        BigDecimal revenue = sources.stream().map(contract -> revenueCalculator.calculate((BigDecimal)contract.get("room_price"),
                (BigDecimal)contract.get("commission"), (BigDecimal)contract.get("discount_amount"), false).revenue()).reduce(ZERO, BigDecimal::add);
        List<PayrollDtos.ItemResponse> filtered = visible.stream().filter(item -> teamId == null || Objects.equals(teamId, item.getTeamId()))
                .filter(item -> userId == null || Objects.equals(userId, item.getUserId())).toList();
        int safePage = Math.max(page, 0), safeSize = boundedSize(size);
        int from = (int)Math.min((long)safePage * safeSize, filtered.size());
        int pages = (int)Math.ceil((double)filtered.size() / safeSize);
        var content = filtered.subList(from, Math.min(from + safeSize, filtered.size()));
        var resultPage = new PageResponse<>(content, safePage, safeSize, filtered.size(), pages, safePage == 0, (long)safePage + 1 >= pages);
        var summary = new PayrollDtos.SummaryResponse(getPeriod(periodId), null, moneyString(revenue), (long)sources.size(), moneyString(salary), content);
        return new PayrollDtos.PreviewResponse(summary, resultPage, now, calculation.problem == null);
    }

    private boolean canReadMember(CurrentUser actor, Map<String,Object> member) {
        return PayrollAccessPolicy.canReadItem(actor, ((Number)member.get("user_id")).longValue(),
                member.get("team_id_snapshot") == null ? null : ((Number)member.get("team_id_snapshot")).longValue());
    }

    private boolean canCalculate(Map<String,Object> member) {
        try {
            PayrollPolicy policy = PayrollPolicy.valueOf((String)member.get("policy"));
            return !policy.requiresBaseSalary() || member.get("base_salary_input") != null;
        } catch (IllegalArgumentException | NullPointerException exception) { return false; }
    }

    private PayrollDtos.ItemResponse computedItem(CurrentUser actor, Map<String,Object> member, PayrollCalculator.Result result, Instant now) {
        boolean teamVisible = PayrollAccessPolicy.canSeeTeamFinancials(actor);
        boolean departmentVisible = PayrollAccessPolicy.canSeeDepartmentFinancials(actor);
        return new PayrollDtos.ItemResponse(null, null, null, ((Number)member.get("user_id")).longValue(),
                (String)member.get("username_snapshot"), (String)member.get("full_name_snapshot"),
                member.get("team_id_snapshot") == null ? null : ((Number)member.get("team_id_snapshot")).longValue(),
                (String)member.get("team_name_snapshot"), (String)member.get("role_snapshot"), (String)member.get("policy"),
                result.personalDealCount, moneyString(result.personalRevenue), teamVisible ? moneyString(result.teamRevenue) : null,
                teamVisible ? moneyString(result.teamOtherRevenue) : null,
                departmentVisible && "DEPARTMENT_HEAD".equals(member.get("policy")) ? moneyString(result.departmentRevenue) : null,
                nullableMoney((BigDecimal)member.get("base_salary_input")), moneyString(result.baseSalaryApplied), moneyString(result.baseSalaryReduction),
                rateString(result.personalCommissionRate), moneyString(result.personalCommissionAmount), rateString(result.teamBonusRate),
                moneyString(result.teamBonusAmount), result.teamBonusEligible, result.headTier, nullableMoney(result.headRevenueBasis),
                rateString(result.headCommissionRate), moneyString(result.headCommissionAmount), moneyString(result.totalSalary), now);
    }

    @Transactional(readOnly = true)
    public PageResponse<PayrollDtos.ContractSourceResponse> previewContracts(CurrentUser actor, Long periodId, Long userId, int page, int size) {
        Map<String,Object> period = requirePeriod(periodId);
        Map<String,Object> member = jdbc.query("SELECT * FROM app.payroll_period_members WHERE period_id=? AND user_id=?",
                rs -> rs.next() ? rowMap(rs) : null, periodId, userId);
        if (member == null || !canReadMember(actor, member)) throw new BusinessException(ErrorCode.PAYROLL_ITEM_NOT_FOUND);
        String scope = actor.getRole() == UserRole.LEADER ? " AND (c.team_id=? OR c.owner_user_id=?)" : "";
        List<Object> args = new ArrayList<>(); args.add(userId); args.add(period.get("period_start")); args.add(period.get("period_end_exclusive"));
        if (actor.getRole() == UserRole.LEADER) { args.add(actor.getTeamId()); args.add(actor.getUserId()); }
        String predicate = " FROM app.contracts c WHERE c.owner_user_id=? AND c.status='ACTIVE' AND c.closed_date>=? AND c.closed_date<?" + scope;
        long total = jdbc.queryForObject("SELECT COUNT(*)" + predicate, Long.class, args.toArray());
        int safePage = Math.max(page, 0), safeSize = boundedSize(size);
        String sql = "SELECT c.*,u.full_name AS owner_name,t.name AS team_name" + predicate.replace(" WHERE ",
                " JOIN app.users u ON u.id=c.owner_user_id JOIN app.teams t ON t.id=c.team_id WHERE ") + " ORDER BY c.closed_date DESC,c.id LIMIT ? OFFSET ?";
        List<PayrollDtos.ContractSourceResponse> rows = jdbc.query(sql, (rs, n) -> new PayrollDtos.ContractSourceResponse(
                rs.getLong("id"), rs.getLong("owner_user_id"), rs.getString("owner_name"), rs.getLong("team_id"), rs.getString("team_name"),
                rs.getString("address"), rs.getObject("closed_date", LocalDate.class), rs.getString("status"),
                moneyString(rs.getBigDecimal("room_price")), moneyString(rs.getBigDecimal("commission")), moneyString(rs.getBigDecimal("discount_amount")),
                moneyString(revenueCalculator.calculate(rs.getBigDecimal("room_price"), rs.getBigDecimal("commission"), rs.getBigDecimal("discount_amount"), false).revenue())),
                append(args, safeSize, (long)safePage * safeSize).toArray());
        int pages = (int)Math.ceil((double)total / safeSize);
        return new PageResponse<>(rows, safePage, safeSize, total, pages, safePage == 0, (long)safePage + 1 >= pages);
    }

    private PayrollDtos.RunResponse saveCalculation(Long periodId, Map<String,Object> period, Long actorId) {
        Calculation calculation = compute(periodId, period);
        if (calculation.problem != null) throw new BusinessException(calculation.problem);
        long configRevision = ((Number)period.get("configuration_revision")).longValue();
        Long revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision),0)+1 FROM app.payroll_calculation_runs WHERE period_id=?", Long.class, periodId);
        jdbc.update("""
                INSERT INTO app.payroll_calculation_runs(period_id,revision,configuration_revision,rule_set_version,
                    department_revenue,department_deal_count,source_fingerprint,calculated_by)
                VALUES(?,?,?,?,?,?,?,?)
                """, periodId, revision, configRevision, RULE_SET, calculation.departmentRevenue, calculation.contracts.size(), calculation.fingerprint, actorId);
        Long runId = jdbc.queryForObject("SELECT id FROM app.payroll_calculation_runs WHERE period_id=? AND revision=?", Long.class, periodId, revision);
        for (Map<String,Object> contract : calculation.contracts) insertContractSnapshot(runId, contract, revenueCalculator);
        for (Map<String,Object> member : calculation.members) {
            Long userId = ((Number) member.get("user_id")).longValue();
            PayrollPolicy policy = PayrollPolicy.valueOf(String.valueOf(member.get("policy")));
            Long teamId = member.get("team_id_snapshot") == null ? null : ((Number) member.get("team_id_snapshot")).longValue();
            BigDecimal base = (BigDecimal) member.get("base_salary_input");
            PayrollCalculator.Result result = resultFor(member, calculation);
            jdbc.update("""
                    INSERT INTO app.payroll_items(run_id,user_id,username_snapshot,full_name_snapshot,team_id_snapshot,
                      team_name_snapshot,role_snapshot,policy_snapshot,personal_deal_count,personal_revenue,team_revenue,
                      team_other_revenue,department_revenue_basis,base_salary_input,base_salary_applied,base_salary_reduction,
                      personal_commission_rate,personal_commission_amount,team_bonus_rate,team_bonus_amount,team_bonus_eligible,
                      head_tier,head_revenue_basis,head_commission_rate,head_commission_amount,total_salary)
                    VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """, runId,userId,member.get("username_snapshot"),member.get("full_name_snapshot"),teamId,
                    member.get("team_name_snapshot"),member.get("role_snapshot"),policy.name(),result.personalDealCount,
                    result.personalRevenue,result.teamRevenue,result.teamOtherRevenue,
                    policy==PayrollPolicy.DEPARTMENT_HEAD?result.departmentRevenue:null,base,result.baseSalaryApplied,
                    result.baseSalaryReduction,result.personalCommissionRate,result.personalCommissionAmount,
                    result.teamBonusRate,result.teamBonusAmount,result.teamBonusEligible,result.headTier,
                    result.headRevenueBasis,result.headCommissionRate,result.headCommissionAmount,result.totalSalary);
        }
        jdbc.update("UPDATE app.payroll_periods SET current_run_id=?,version=version+1,updated_by=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",
                runId, actorId, periodId);
        auditService.record(actorId, actorId == null ? "AUTO_SAVE" : "SAVE", "PAYROLL_PERIOD", periodId, null, null, null, null, null);
        return getRun(runId);
    }

    @Transactional(readOnly = true)
    public PayrollDtos.SummaryResponse summary(CurrentUser actor, Long periodId, Long runId) {
        PayrollDtos.PeriodResponse period = getPeriod(periodId);
        Long selectedRun = resolveRun(periodId, runId);
        if (selectedRun == null) {
            if (!isAdmin(actor)) throw new BusinessException(ErrorCode.PAYROLL_PERIOD_NOT_FOUND);
            return new PayrollDtos.SummaryResponse(period, null, "0.00", 0L, "0.00", List.of());
        }
        Map<String,Object> run = requireRun(selectedRun, periodId);
        requireRunScope(actor,selectedRun);
        List<PayrollDtos.ItemResponse> items = scopedItemRows(actor, selectedRun, null, null, 0, 100);
        BigDecimal totalSalary = scopedTotalSalary(actor,selectedRun);
        BigDecimal revenue = scopedRevenue(actor, selectedRun, run);
        long count = scopedDealCount(actor, selectedRun, run);
        return new PayrollDtos.SummaryResponse(period, runRow(actor, run), moneyString(revenue), count,
                moneyString(totalSalary), items);
    }

    @Transactional(readOnly = true)
    public PageResponse<PayrollDtos.ItemResponse> items(CurrentUser actor, Long periodId, Long runId,
                                                         int page, int size, Long teamId, Long userId) {
        Long selectedRun = resolveRun(periodId, runId);
        if (selectedRun == null) {
            if (!isAdmin(actor)) throw new BusinessException(ErrorCode.PAYROLL_PERIOD_NOT_FOUND);
            return new PageResponse<>(List.of(), 0, boundedSize(size), 0, 0, true, true);
        }
        requireRun(selectedRun, periodId);
        requireRunScope(actor,selectedRun);
        int safePage = Math.max(page, 0), safeSize = boundedSize(size);
        long total = scopedItemCount(actor, selectedRun, teamId, userId);
        List<PayrollDtos.ItemResponse> content = scopedItemRows(actor, selectedRun, teamId, userId, safePage, safeSize);
        int pages = (int) Math.ceil((double) total / safeSize);
        return new PageResponse<>(content, safePage, safeSize, total, pages, safePage == 0, (long)safePage + 1 >= pages);
    }

    @Transactional(readOnly = true)
    public PayrollDtos.ItemResponse item(CurrentUser actor, Long itemId) {
        Map<String,Object> row = jdbc.query("""
                SELECT i.*,r.revision,r.calculated_at FROM app.payroll_items i
                JOIN app.payroll_calculation_runs r ON r.id=i.run_id WHERE i.id=?
                """, rs -> rs.next() ? rowMap(rs) : null, itemId);
        if (row == null) throw new BusinessException(ErrorCode.PAYROLL_ITEM_NOT_FOUND);
        requireItemScope(actor, row);
        return itemRow(actor, row);
    }

    @Transactional(readOnly = true)
    public PageResponse<PayrollDtos.ContractSourceResponse> contracts(CurrentUser actor, Long itemId, int page, int size) {
        Map<String,Object> item = jdbc.query("SELECT * FROM app.payroll_items WHERE id=?",
                rs -> rs.next() ? rowMap(rs) : null, itemId);
        if (item == null) throw new BusinessException(ErrorCode.PAYROLL_ITEM_NOT_FOUND);
        requireItemScope(actor, item);
        int p=Math.max(0,page), s=boundedSize(size);
        long offset=(long)p*s;
        Long userId=((Number)item.get("user_id")).longValue();
        Long runId=((Number)item.get("run_id")).longValue();
        String where=" AND owner_user_id_snapshot=?";
        List<Object> args=new ArrayList<>(List.of(runId,userId));
        if (isAdmin(actor)) { /* Admin sees source contracts for the selected employee only. */ }
        else if(actor.getRole()==UserRole.LEADER) { where+=" AND (team_id_snapshot=? OR owner_user_id_snapshot=?)"; args.add(actor.getTeamId()); args.add(actor.getUserId()); }
        else { where+=" AND owner_user_id_snapshot=?"; args.add(actor.getUserId()); }
        long total=jdbc.queryForObject("SELECT COUNT(*) FROM app.payroll_contract_snapshots WHERE run_id=?"+where,Long.class,args.toArray());
        List<PayrollDtos.ContractSourceResponse> rows=jdbc.query("""
                SELECT contract_id,owner_user_id_snapshot,owner_name_snapshot,team_id_snapshot,team_name_snapshot,
                  address_snapshot,closed_date_snapshot,status_snapshot,room_price_snapshot,commission_percent_snapshot,
                  discount_amount_snapshot,revenue_amount FROM app.payroll_contract_snapshots WHERE run_id=?
                """+where+" ORDER BY closed_date_snapshot DESC,contract_id LIMIT ? OFFSET ?",(rs,n)->new PayrollDtos.ContractSourceResponse(
                rs.getLong("contract_id"),rs.getLong("owner_user_id_snapshot"),rs.getString("owner_name_snapshot"),
                rs.getLong("team_id_snapshot"),rs.getString("team_name_snapshot"),rs.getString("address_snapshot"),
                rs.getObject("closed_date_snapshot",LocalDate.class),rs.getString("status_snapshot"),
                moneyString(rs.getBigDecimal("room_price_snapshot")),moneyString(rs.getBigDecimal("commission_percent_snapshot")),
                moneyString(rs.getBigDecimal("discount_amount_snapshot")),moneyString(rs.getBigDecimal("revenue_amount"))),
                append(args,s,offset).toArray());
        int pages=(int)Math.ceil((double)total/s);
        return new PageResponse<>(rows,p,s,total,pages,p==0,(long)p+1>=pages);
    }

    @Transactional(readOnly = true)
    public List<PayrollDtos.RunResponse> runs(CurrentUser actor, Long periodId) {
        requirePeriod(periodId);
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT * FROM app.payroll_calculation_runs WHERE period_id=? ORDER BY revision DESC",periodId);
        List<PayrollDtos.RunResponse> result=new ArrayList<>();
        for(Map<String,Object> row:rows) {
            Long id=((Number)row.get("id")).longValue();
            long count=scopedItemCount(actor,id,null,null);
            if(isAdmin(actor)||count>0) result.add(runRow(actor, row));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public PayrollDtos.SourceStatusResponse sourceStatus(CurrentUser actor, Long periodId) {
        requireAdmin(actor);
        Map<String,Object> period=requirePeriod(periodId);
        Long runId=(Long)period.get("current_run_id");
        if(runId==null) return new PayrollDtos.SourceStatusResponse(periodId,null,true,"");
        // Any source or configuration change is explicitly detected by comparing a canonical live-source digest.
        String current=liveFingerprint(periodId,asLocalDate(period.get("period_start")),asLocalDate(period.get("period_end_exclusive")),
                ((Number)period.get("configuration_revision")).longValue());
        String saved=jdbc.queryForObject("SELECT source_fingerprint FROM app.payroll_calculation_runs WHERE id=?",String.class,runId);
        boolean configChanged=((Number)period.get("configuration_revision")).longValue()!=jdbc.queryForObject(
                "SELECT configuration_revision FROM app.payroll_calculation_runs WHERE id=?",Long.class,runId);
        return new PayrollDtos.SourceStatusResponse(periodId,runId,configChanged||!Objects.equals(saved,current),current);
    }

    @Transactional(readOnly = true)
    public byte[] export(CurrentUser actor, Long periodId, Long runId, Long teamId, Long userId) {
        Long selectedRun=resolveRun(periodId,runId);
        if(selectedRun==null) throw new BusinessException(ErrorCode.PAYROLL_NOT_CALCULATED);
        requireRun(selectedRun,periodId);
        requireRunScope(actor,selectedRun);
        long exportCount=scopedItemCount(actor,selectedRun,teamId,userId);
        if(exportCount>10000) throw new BusinessException(ErrorCode.PAYROLL_EXPORT_LIMIT);
        int pageCount=(int)Math.ceil((double)exportCount/100);
        List<PayrollDtos.ItemResponse> rows=new ArrayList<>();
        for(int page=0;page<pageCount;page++) rows.addAll(scopedItemRows(actor,selectedRun,teamId,userId,page,100));
        return exportRows(rows);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public byte[] exportPreview(CurrentUser actor, Long periodId, Long teamId, Long userId) {
        PayrollDtos.PreviewResponse first = preview(actor, periodId, 0, 100, teamId, userId);
        if (first.getPage().getTotalElements() > 10000) throw new BusinessException(ErrorCode.PAYROLL_EXPORT_LIMIT);
        List<PayrollDtos.ItemResponse> rows = new ArrayList<>(first.getPage().getContent());
        for (int page=1; page<first.getPage().getTotalPages(); page++) {
            rows.addAll(preview(actor, periodId, page, 100, teamId, userId).getPage().getContent());
        }
        return exportRows(rows);
    }

    private byte[] exportRows(List<PayrollDtos.ItemResponse> rows) {
        try(XSSFWorkbook workbook=new XSSFWorkbook(); ByteArrayOutputStream output=new ByteArrayOutputStream()) {
            Sheet sheet=workbook.createSheet("Bảng lương");
            String[] headers={"Mã nhân viên","Họ tên","Team","Chính sách","Số deal","Doanh thu cá nhân","Lương cứng áp dụng","Hoa hồng cá nhân","Thưởng team","Tổng lương","Revision"};
            Row header=sheet.createRow(0); for(int c=0;c<headers.length;c++) header.createCell(c).setCellValue(headers[c]);
            int line=1;
            for(PayrollDtos.ItemResponse item:rows) {
                Row row=sheet.createRow(line++);
                String[] values={safeExcel(item.getUsername()),safeExcel(item.getFullName()),safeExcel(item.getTeamName()),
                        item.getPolicy(),String.valueOf(item.getPersonalDealCount()),item.getPersonalRevenue(),item.getBaseSalaryApplied(),
                        item.getPersonalCommissionAmount(),item.getTeamBonusAmount(),item.getTotalSalary(),item.getRevision() == null ? "Tạm tính" : String.valueOf(item.getRevision())};
                for(int c=0;c<values.length;c++) row.createCell(c).setCellValue(values[c]);
            }
            for(int c=0;c<headers.length;c++) sheet.setColumnWidth(c,Math.min(40*256,Math.max(16*256,headers[c].length()*700)));
            workbook.write(output); return output.toByteArray();
        } catch(Exception e) { throw new IllegalStateException("Unable to export payroll workbook",e); }
    }

    private BigDecimal scopedRevenue(CurrentUser actor, Long runId, Map<String,Object> run) {
        if(isAdmin(actor)) return (BigDecimal)run.get("department_revenue");
        if(actor.getRole()==UserRole.LEADER) return jdbc.queryForObject("SELECT COALESCE(SUM(revenue_amount),0) FROM app.payroll_contract_snapshots WHERE run_id=? AND (team_id_snapshot=? OR owner_user_id_snapshot=?)",BigDecimal.class,runId,actor.getTeamId(),actor.getUserId());
        return jdbc.queryForObject("SELECT COALESCE(SUM(revenue_amount),0) FROM app.payroll_contract_snapshots WHERE run_id=? AND owner_user_id_snapshot=?",BigDecimal.class,runId,actor.getUserId());
    }
    private long scopedDealCount(CurrentUser actor, Long runId, Map<String,Object> run) {
        if(isAdmin(actor)) return ((Number)run.get("department_deal_count")).longValue();
        if(actor.getRole()==UserRole.LEADER) return jdbc.queryForObject("SELECT COUNT(*) FROM app.payroll_contract_snapshots WHERE run_id=? AND (team_id_snapshot=? OR owner_user_id_snapshot=?)",Long.class,runId,actor.getTeamId(),actor.getUserId());
        return jdbc.queryForObject("SELECT COUNT(*) FROM app.payroll_contract_snapshots WHERE run_id=? AND owner_user_id_snapshot=?",Long.class,runId,actor.getUserId());
    }
    private long scopedItemCount(CurrentUser actor,Long runId,Long teamId,Long userId) {
        Scope scope=scope(actor,runId,teamId,userId);
        return jdbc.queryForObject("SELECT COUNT(*) FROM app.payroll_items i WHERE i.run_id=? AND "+scope.sql,Long.class,scope.args.toArray());
    }
    private BigDecimal scopedTotalSalary(CurrentUser actor,Long runId) {
        Scope scope=scope(actor,runId,null,null);
        return jdbc.queryForObject("SELECT COALESCE(SUM(i.total_salary),0) FROM app.payroll_items i WHERE i.run_id=? AND "+scope.sql,
                BigDecimal.class,scope.args.toArray());
    }
    private void requireRunScope(CurrentUser actor,Long runId) {
        if(!isAdmin(actor)&&scopedItemCount(actor,runId,null,null)==0) throw new BusinessException(ErrorCode.PAYROLL_PERIOD_NOT_FOUND);
    }
    private List<PayrollDtos.ItemResponse> scopedItemRows(CurrentUser actor,Long runId,Long teamId,Long userId,int page,int size) {
        Scope scope=scope(actor,runId,teamId,userId);
        List<Object> args=new ArrayList<>(scope.args); args.add(boundedSize(size)); args.add((long)Math.max(page,0)*boundedSize(size));
        return jdbc.query("""
                SELECT i.*,r.revision,r.calculated_at FROM app.payroll_items i
                JOIN app.payroll_calculation_runs r ON r.id=i.run_id WHERE i.run_id=?
                """.stripTrailing()+" AND "+scope.sql+
                " ORDER BY i.team_name_snapshot NULLS FIRST,i.full_name_snapshot LIMIT ? OFFSET ?",(rs,n)->itemRow(actor, rs),args.toArray());
    }
    private Scope scope(CurrentUser actor,Long runId,Long teamId,Long userId) {
        List<Object> args=new ArrayList<>(); args.add(runId);
        String sql;
        if(isAdmin(actor)) sql="TRUE";
        else if(actor.getRole()==UserRole.LEADER) { sql="(i.team_id_snapshot=? OR i.user_id=?)"; args.add(actor.getTeamId()); args.add(actor.getUserId()); }
        else { sql="i.user_id=?"; args.add(actor.getUserId()); }
        if(teamId!=null) { sql="("+sql+") AND i.team_id_snapshot=?"; args.add(teamId); }
        if(userId!=null) { sql="("+sql+") AND i.user_id=?"; args.add(userId); }
        return new Scope(sql,args);
    }
    private void requireItemScope(CurrentUser actor,Map<String,Object> item) {
        Long userId=((Number)item.get("user_id")).longValue();
        Long teamId=item.get("team_id_snapshot")==null?null:((Number)item.get("team_id_snapshot")).longValue();
        if(!PayrollAccessPolicy.canReadItem(actor,userId,teamId)) throw new BusinessException(ErrorCode.PAYROLL_ITEM_NOT_FOUND);
    }
    private PayrollDtos.PeriodResponse getPeriod(Long id) {
        Map<String,Object> row=requirePeriod(id);
        Long runId=(Long)row.get("current_run_id"); Long revision=null; Instant calculated=null;
        if(runId!=null) {
            Map<String,Object> run=jdbc.queryForMap("SELECT revision,calculated_at FROM app.payroll_calculation_runs WHERE id=?",runId);
            revision=((Number)run.get("revision")).longValue(); calculated=asInstant(run.get("calculated_at"));
        }
        PayrollDtos.PeriodResponse response = new PayrollDtos.PeriodResponse(id,asLocalDate(row.get("period_start")),asLocalDate(row.get("period_end_exclusive")),
                ((Number)row.get("version")).longValue(),((Number)row.get("configuration_revision")).longValue(),runId,
                revision,calculated,runId!=null&&((Number)row.get("configuration_revision")).longValue()!=
                jdbc.queryForObject("SELECT configuration_revision FROM app.payroll_calculation_runs WHERE id=?",Long.class,runId));
        response.setAutomaticallySavedAt(asInstant(row.get("automatically_saved_at")));
        return response;
    }
    private PayrollDtos.PeriodResponse periodRow(ResultSet rs,int row) throws SQLException {
        Long runId=(Long)rs.getObject("current_run_id"); Long revision=(Long)rs.getObject("revision");
        Long config=rs.getLong("configuration_revision");
        Long runConfig=(Long)rs.getObject("run_configuration_revision");
        PayrollDtos.PeriodResponse response = new PayrollDtos.PeriodResponse(rs.getLong("id"),rs.getObject("period_start",LocalDate.class),
                rs.getObject("period_end_exclusive",LocalDate.class),rs.getLong("version"),config,runId,revision,
                instant(rs,"calculated_at"),runId!=null&&runConfig!=null&&config.longValue()!=runConfig.longValue());
        response.setAutomaticallySavedAt(instant(rs,"automatically_saved_at"));
        return response;
    }
    private Map<String,Object> requirePeriod(Long id) {
        try { return jdbc.queryForMap("SELECT * FROM app.payroll_periods WHERE id=?",id); }
        catch(org.springframework.dao.EmptyResultDataAccessException e) { throw new BusinessException(ErrorCode.PAYROLL_PERIOD_NOT_FOUND); }
    }
    private Map<String,Object> lockAndCheckVersion(Long id,Long expected) {
        Map<String,Object> period=jdbc.query("SELECT * FROM app.payroll_periods WHERE id=? FOR UPDATE",rs->rs.next()?rowMap(rs):null,id);
        if(period==null) throw new BusinessException(ErrorCode.PAYROLL_PERIOD_NOT_FOUND);
        if(expected==null||((Number)period.get("version")).longValue()!=expected) throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        return period;
    }
    private Long resolveRun(Long periodId,Long runId) {
        Map<String,Object> period=requirePeriod(periodId);
        return runId==null?(Long)period.get("current_run_id"):runId;
    }
    private Map<String,Object> requireRun(Long runId,Long periodId) {
        Map<String,Object> row=jdbc.query("SELECT * FROM app.payroll_calculation_runs WHERE id=? AND period_id=?",rs->rs.next()?rowMap(rs):null,runId,periodId);
        if(row==null) throw new BusinessException(ErrorCode.PAYROLL_RUN_NOT_FOUND);
        return row;
    }
    private PayrollDtos.RunResponse getRun(Long runId) { return runRow(jdbc.queryForMap("SELECT * FROM app.payroll_calculation_runs WHERE id=?",runId)); }
    private PayrollDtos.RunResponse runRow(Map<String,Object> r) {
        return runRow(r, true);
    }
    private PayrollDtos.RunResponse runRow(CurrentUser actor, Map<String,Object> r) {
        return runRow(r, PayrollAccessPolicy.canSeeDepartmentFinancials(actor));
    }
    private PayrollDtos.RunResponse runRow(Map<String,Object> r, boolean includeDepartmentTotals) {
        return new PayrollDtos.RunResponse(((Number)r.get("id")).longValue(),((Number)r.get("period_id")).longValue(),
                ((Number)r.get("revision")).longValue(),((Number)r.get("configuration_revision")).longValue(),
                (String)r.get("rule_set_version"),includeDepartmentTotals?moneyString((BigDecimal)r.get("department_revenue")):null,
                includeDepartmentTotals?((Number)r.get("department_deal_count")).longValue():null,
                includeDepartmentTotals?(String)r.get("source_fingerprint"):null,
                includeDepartmentTotals && r.get("calculated_by") != null?((Number)r.get("calculated_by")).longValue():null,asInstant(r.get("calculated_at")));
    }
    private PayrollDtos.MemberResponse memberRow(ResultSet rs,int n) throws SQLException {
        return new PayrollDtos.MemberResponse(rs.getLong("id"),rs.getLong("user_id"),rs.getString("username_snapshot"),
                rs.getString("full_name_snapshot"),(Long)rs.getObject("team_id_snapshot"),rs.getString("team_name_snapshot"),
                rs.getString("role_snapshot"),rs.getString("policy"),nullableMoney(rs.getBigDecimal("base_salary_input")),
                rs.getBoolean("included"),rs.getString("note"));
    }
    private PayrollDtos.MemberResponse memberRow(Map<String,Object> r) {
        return new PayrollDtos.MemberResponse(((Number)r.get("id")).longValue(),((Number)r.get("user_id")).longValue(),
                (String)r.get("username_snapshot"),(String)r.get("full_name_snapshot"),
                r.get("team_id_snapshot")==null?null:((Number)r.get("team_id_snapshot")).longValue(),
                (String)r.get("team_name_snapshot"),(String)r.get("role_snapshot"),(String)r.get("policy"),
                nullableMoney((BigDecimal)r.get("base_salary_input")),Boolean.TRUE.equals(r.get("included")),(String)r.get("note"));
    }
    private PayrollDtos.ItemResponse itemRow(CurrentUser actor, ResultSet rs) throws SQLException {
        boolean teamDetailsVisible=PayrollAccessPolicy.canSeeTeamFinancials(actor);
        boolean departmentDetailsVisible=PayrollAccessPolicy.canSeeDepartmentFinancials(actor);
        return new PayrollDtos.ItemResponse(rs.getLong("id"),rs.getLong("run_id"),rs.getLong("revision"),rs.getLong("user_id"),
                rs.getString("username_snapshot"),rs.getString("full_name_snapshot"),(Long)rs.getObject("team_id_snapshot"),
                rs.getString("team_name_snapshot"),rs.getString("role_snapshot"),rs.getString("policy_snapshot"),
                rs.getLong("personal_deal_count"),moneyString(rs.getBigDecimal("personal_revenue")),teamDetailsVisible?moneyString(rs.getBigDecimal("team_revenue")):null,
                teamDetailsVisible?moneyString(rs.getBigDecimal("team_other_revenue")):null,departmentDetailsVisible?nullableMoney(rs.getBigDecimal("department_revenue_basis")):null,
                nullableMoney(rs.getBigDecimal("base_salary_input")),moneyString(rs.getBigDecimal("base_salary_applied")),
                moneyString(rs.getBigDecimal("base_salary_reduction")),rateString(rs.getBigDecimal("personal_commission_rate")),
                moneyString(rs.getBigDecimal("personal_commission_amount")),rateString(rs.getBigDecimal("team_bonus_rate")),
                moneyString(rs.getBigDecimal("team_bonus_amount")),rs.getBoolean("team_bonus_eligible"),rs.getString("head_tier"),
                nullableMoney(rs.getBigDecimal("head_revenue_basis")),rateString(rs.getBigDecimal("head_commission_rate")),
                moneyString(rs.getBigDecimal("head_commission_amount")),moneyString(rs.getBigDecimal("total_salary")),instant(rs,"calculated_at"));
    }
    private PayrollDtos.ItemResponse itemRow(CurrentUser actor, Map<String,Object> r) {
        boolean teamDetailsVisible=PayrollAccessPolicy.canSeeTeamFinancials(actor);
        boolean departmentDetailsVisible=PayrollAccessPolicy.canSeeDepartmentFinancials(actor);
        return new PayrollDtos.ItemResponse(((Number)r.get("id")).longValue(),((Number)r.get("run_id")).longValue(),
                ((Number)r.get("revision")).longValue(),((Number)r.get("user_id")).longValue(),(String)r.get("username_snapshot"),
                (String)r.get("full_name_snapshot"),r.get("team_id_snapshot")==null?null:((Number)r.get("team_id_snapshot")).longValue(),
                (String)r.get("team_name_snapshot"),(String)r.get("role_snapshot"),(String)r.get("policy_snapshot"),
                ((Number)r.get("personal_deal_count")).longValue(),moneyString((BigDecimal)r.get("personal_revenue")),
                teamDetailsVisible?moneyString((BigDecimal)r.get("team_revenue")):null,
                teamDetailsVisible?moneyString((BigDecimal)r.get("team_other_revenue")):null,
                departmentDetailsVisible?nullableMoney((BigDecimal)r.get("department_revenue_basis")):null,nullableMoney((BigDecimal)r.get("base_salary_input")),
                moneyString((BigDecimal)r.get("base_salary_applied")),moneyString((BigDecimal)r.get("base_salary_reduction")),
                rateString((BigDecimal)r.get("personal_commission_rate")),moneyString((BigDecimal)r.get("personal_commission_amount")),
                rateString((BigDecimal)r.get("team_bonus_rate")),moneyString((BigDecimal)r.get("team_bonus_amount")),
                Boolean.TRUE.equals(r.get("team_bonus_eligible")),(String)r.get("head_tier"),nullableMoney((BigDecimal)r.get("head_revenue_basis")),
                rateString((BigDecimal)r.get("head_commission_rate")),moneyString((BigDecimal)r.get("head_commission_amount")),
                moneyString((BigDecimal)r.get("total_salary")),asInstant(r.get("calculated_at")));
    }
    private int insertMember(Long periodId,Long userId,Map<String,Object> user,Long actorId) {
        PayrollPolicy inherited = inheritedPolicy((String) user.get("role"), (String) user.get("policy"));
        return jdbc.update("""
                INSERT INTO app.payroll_period_members(period_id,user_id,team_id_snapshot,team_name_snapshot,username_snapshot,
                  full_name_snapshot,role_snapshot,updated_by,policy,base_salary_input,included,note)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(period_id,user_id) DO NOTHING
                """,periodId,userId,user.get("team_id"),user.get("team_name"),user.get("username"),user.get("full_name"),user.get("role"),actorId,
                inherited == null ? null : inherited.name(),
                inherited != null && inherited.requiresBaseSalary() ? user.get("base_salary_input") : null,
                inherited != null && Boolean.TRUE.equals(user.get("included")), user.get("note"));
    }
    static PayrollPolicy inheritedPolicy(String role, String previousPolicy) {
        if (previousPolicy == null) return null;
        return PayrollPolicy.valueOf(previousPolicy);
    }
    private Map<String,Object> queryUser(Long userId) {
        Map<String,Object> row=jdbc.query("""
                SELECT u.id,u.username,u.full_name,u.role,u.team_id,t.name AS team_name FROM app.users u
                LEFT JOIN app.teams t ON t.id=u.team_id WHERE u.id=?
                """,rs->rs.next()?rowMap(rs):null,userId);
        if(row==null) throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        return row;
    }
    private void bumpConfiguration(Long periodId,Long actorId) {
        jdbc.update("UPDATE app.payroll_periods SET configuration_revision=configuration_revision+1,version=version+1,updated_by=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",actorId,periodId);
    }
    private String liveFingerprint(Long periodId,LocalDate start,LocalDate end,long configRevision) {
        return compute(periodId, Map.of("period_start", start, "period_end_exclusive", end, "configuration_revision", configRevision)).fingerprint;
    }
    private void insertContractSnapshot(Long runId,Map<String,Object> c,RevenueCalculator calculator) {
        BigDecimal revenue=calculator.calculate((BigDecimal)c.get("room_price"),(BigDecimal)c.get("commission"),
                (BigDecimal)c.get("discount_amount"),false).revenue();
        jdbc.update("""
                INSERT INTO app.payroll_contract_snapshots(run_id,contract_id,contract_version,owner_user_id_snapshot,
                    owner_name_snapshot,team_id_snapshot,team_name_snapshot,owner_role_at_close_snapshot,address_snapshot,
                    closed_date_snapshot,status_snapshot,room_price_snapshot,commission_percent_snapshot,discount_amount_snapshot,revenue_amount)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,runId,c.get("id"),c.get("version"),c.get("owner_user_id"),c.get("owner_name"),c.get("team_id"),c.get("team_name"),
                c.get("owner_role_at_close"),c.get("address"),c.get("closed_date"),c.get("status"),c.get("room_price"),c.get("commission"),
                c.get("discount_amount"),revenue);
    }
    private static void requireAdmin(CurrentUser actor) { if(!isAdmin(actor)) throw new BusinessException(ErrorCode.AUTH_FORBIDDEN); }
    private static boolean isAdmin(CurrentUser actor) { return PayrollAccessPolicy.isAdmin(actor); }
    private static String cleanNote(String note) { if(note==null)return null; String n=note.trim(); if(n.length()>500) throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT); return n.isEmpty()?null:n; }
    private static String safeExcel(String value) {
        if(value==null) return "";
        return value.matches("^[\\s]*[=+\\-@].*") ? "'"+value : value;
    }
    private static BigDecimal parseMoney(String raw,boolean required) {
        if(raw==null||raw.isBlank()) { if(required) throw new BusinessException(ErrorCode.PAYROLL_CONFIG_INCOMPLETE); return null; }
        try {
            BigDecimal amount=new BigDecimal(raw.trim());
            if(amount.signum()<0||amount.scale()>2||amount.precision()>15) throw new NumberFormatException();
            return amount.setScale(2,RoundingMode.UNNECESSARY);
        } catch(NumberFormatException ex) { throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT); }
    }
    private static String moneyString(BigDecimal value) { return (value==null?ZERO:value).setScale(2,RoundingMode.HALF_UP).toPlainString(); }
    private static String rateString(BigDecimal value) { return (value==null?ZERO:value).setScale(5,RoundingMode.HALF_UP).toPlainString(); }
    static LocalDate asLocalDate(Object value) {
        if (value instanceof LocalDate date) return date;
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        throw new IllegalArgumentException("Unsupported SQL date value: " + (value == null ? "null" : value.getClass().getName()));
    }
    private static Instant instant(ResultSet rs,String column) throws SQLException { java.sql.Timestamp value=rs.getTimestamp(column); return value==null?null:value.toInstant(); }
    private static Instant asInstant(Object value) {
        if(value instanceof Instant instant) return instant;
        if(value instanceof java.sql.Timestamp timestamp) return timestamp.toInstant();
        if(value instanceof java.time.OffsetDateTime offsetDateTime) return offsetDateTime.toInstant();
        return null;
    }
    private static String nullableMoney(BigDecimal value) { return value==null?null:moneyString(value); }
    private static int boundedSize(int size) { return Math.min(Math.max(size,1),100); }
    private static String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch(Exception e) { throw new IllegalStateException(e); }
    }
    private static Map<String,Object> rowMap(ResultSet rs) throws SQLException {
        java.util.LinkedHashMap<String,Object> row=new java.util.LinkedHashMap<>();
        var meta=rs.getMetaData(); for(int i=1;i<=meta.getColumnCount();i++) row.put(meta.getColumnLabel(i),rs.getObject(i)); return row;
    }
    private static List<Object> append(List<Object> args,Object... more) { List<Object> result=new ArrayList<>(args); java.util.Collections.addAll(result,more); return result; }
    private static final class Scope {
        private final String sql;
        private final List<Object> args;
        private Scope(String sql,List<Object> args) { this.sql=sql; this.args=args; }
    }

    private static final class Calculation {
        final List<Map<String,Object>> allMembers;
        final List<Map<String,Object>> members;
        final List<Map<String,Object>> contracts;
        final Map<Long,BigDecimal> revenueByUser;
        final Map<Long,Long> dealsByUser;
        final Map<Long,BigDecimal> revenueByTeam;
        final Map<String,BigDecimal> teamOwnerRevenue;
        final BigDecimal departmentRevenue;
        final String fingerprint;
        final ErrorCode problem;
        Calculation(List<Map<String,Object>> allMembers, List<Map<String,Object>> contracts, Map<Long,BigDecimal> revenueByUser,
                    Map<Long,Long> dealsByUser, Map<Long,BigDecimal> revenueByTeam, Map<String,BigDecimal> teamOwnerRevenue,
                    BigDecimal departmentRevenue, String fingerprint, ErrorCode problem) {
            this.allMembers=allMembers; this.members=allMembers.stream().filter(member -> Boolean.TRUE.equals(member.get("included"))).toList();
            this.contracts=contracts; this.revenueByUser=revenueByUser; this.dealsByUser=dealsByUser; this.revenueByTeam=revenueByTeam;
            this.teamOwnerRevenue=teamOwnerRevenue; this.departmentRevenue=departmentRevenue; this.fingerprint=fingerprint; this.problem=problem;
        }
    }
}
