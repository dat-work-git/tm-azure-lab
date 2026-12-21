package com.service.teammanagementv2.payroll.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PayrollPeriodInitializationTest {
    private static final LocalDate START = LocalDate.of(2026, 11, 6);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final CurrentUser admin = new CurrentUser(1L, "admin", UserRole.ADMIN, null);
    private final PayrollService service = new PayrollService(jdbc, mock(RevenueCalculator.class),
            mock(PayrollCalculator.class), audit,
            Clock.fixed(Instant.parse("2026-11-05T17:00:00Z"), ZoneOffset.UTC));

    @Test
    void automaticallyCreatesCurrentPeriodAtVietnameseMidnightOnTheSixth() {
        stubNewPeriod(List.of());

        var period = service.ensureCurrentPeriod(admin);

        assertThat(period.getPeriodStart()).isEqualTo(START);
        assertThat(period.getPeriodEndExclusive()).isEqualTo(LocalDate.of(2026, 12, 6));
        verify(jdbc).query(contains("RETURNING id"), any(ResultSetExtractor.class),
                eq(START), eq(START.plusMonths(1)), eq(1L), eq(1L));
        verify(audit).record(1L, "CREATE", "PAYROLL_PERIOD", 101L, null, null, null, null, null);
    }

    @Test
    void schedulerInitializesPeriodWithoutImpersonatingAnAdmin() {
        stubNewPeriod(List.of());
        service.ensureAutomaticCurrentPeriod();
        verify(jdbc).query(contains("RETURNING id"), any(ResultSetExtractor.class),
                eq(START), eq(START.plusMonths(1)), isNull(), isNull());
        verify(audit).record(null, "CREATE", "PAYROLL_PERIOD", 101L, null, null, null, null, null);
    }

    @Test
    void openingExistingPeriodDoesNotOverwriteSettingsOrCalculateSalary() {
        when(jdbc.query(contains("RETURNING id"), any(ResultSetExtractor.class), any(), any(), any(), any()))
                .thenReturn(null);
        when(jdbc.queryForObject(anyString(), eq(Long.class), eq(START))).thenReturn(101L);
        stubPeriodRow();

        var first = service.ensureCurrentPeriod(admin);
        var second = service.ensureCurrentPeriod(admin);

        assertThat(first.getId()).isEqualTo(second.getId()).isEqualTo(101L);
        assertThat(first.getCurrentRunId()).isNull();
        verify(jdbc, never()).queryForList(anyString(), any(LocalDate.class), any(LocalDate.class), any(LocalDate.class), any(LocalDate.class), anyLong());
        verifyNoInteractions(audit);
    }

    @Test
    void inheritsPolicyBaseSalaryParticipationAndNoteWithCurrentTeamSnapshot() {
        Map<String, Object> previous = person("USER", "BASE_PLUS_30", true);
        previous.put("base_salary_input", new BigDecimal("4800000.00"));
        previous.put("note", "Lương đã thỏa thuận");
        stubNewPeriod(List.of(previous));

        service.ensureCurrentPeriod(admin);

        verifyMemberInsert("BASE_PLUS_30", new BigDecimal("4800000.00"), true, "Lương đã thỏa thuận");
        assertThat(previous.get("policy")).isEqualTo("BASE_PLUS_30");
        verify(jdbc).queryForList(contains("p.period_start < ?"), eq(START), eq(START), eq(START), eq(START.plusMonths(1)), eq(101L));
    }

    @Test
    void inheritsExcludedStateInsteadOfReenablingEmployee() {
        stubNewPeriod(List.of(person("USER", "PERCENT_50", false)));

        service.ensureCurrentPeriod(admin);

        verifyMemberInsert("PERCENT_50", null, false, null);
    }

    @Test
    void changedRoleRequiresCompatiblePolicyInsteadOfInheritingOldCommission() {
        stubNewPeriod(List.of(person("LEADER", "PERCENT_50", true)));

        service.ensureCurrentPeriod(admin);

        verifyMemberInsert(null, null, false, null);
    }

    @Test
    void firstTimeEmployeeIsNotAssignedAnArbitrarySalaryPolicy() {
        stubNewPeriod(List.of(person("USER", null, false)));

        service.ensureCurrentPeriod(admin);

        verifyMemberInsert(null, null, false, null);
    }

    @Test
    void synchronizeNewEmployeesUsesTheSameInheritanceWithoutOverwritingExistingRows() {
        when(jdbc.query(contains("FOR UPDATE"), any(ResultSetExtractor.class), eq(101L)))
                .thenReturn(periodRow());
        stubPeople(List.of(person("USER", "PERCENT_60", true)));
        stubPeriodRow();

        service.synchronizeMembers(admin, 101L, 0L);

        verifyMemberInsert("PERCENT_60", null, true, null);
        verify(jdbc).queryForList(contains("NOT EXISTS (SELECT 1 FROM app.payroll_period_members existing"),
                eq(START), eq(START), eq(START), eq(START.plusMonths(1)), eq(101L));
        verify(jdbc).update(contains("configuration_revision=configuration_revision+1"), eq(1L), eq(101L));
    }

    @Test
    void leadersAndMembersCannotInitializePayrollPeriods() {
        for (UserRole role : List.of(UserRole.LEADER, UserRole.USER)) {
            assertThatThrownBy(() -> service.ensureCurrentPeriod(new CurrentUser(2L, "user", role, 1L)))
                    .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        }
        verifyNoInteractions(jdbc, audit);
    }

    @Test
    void legacyCreationStillRejectsInvalidDatesAndDuplicates() {
        assertThatThrownBy(() -> service.createPeriod(admin, LocalDate.of(2026, 11, 9)))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.PAYROLL_PERIOD_INVALID);
        assertThatThrownBy(() -> service.createPeriod(admin, null))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.PAYROLL_PERIOD_INVALID);
        when(jdbc.query(contains("RETURNING id"), any(ResultSetExtractor.class), any(), any(), any(), any()))
                .thenReturn(null);
        assertThatThrownBy(() -> service.createPeriod(admin, START))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.PAYROLL_PERIOD_EXISTS);
        verifyNoInteractions(audit);
    }

    private void stubNewPeriod(List<Map<String, Object>> people) {
        when(jdbc.query(contains("RETURNING id"), any(ResultSetExtractor.class), any(), any(), any(), any()))
                .thenReturn(101L);
        stubPeople(people);
        stubPeriodRow();
    }

    private void stubPeople(List<Map<String, Object>> people) {
        when(jdbc.queryForList(contains("LEFT JOIN LATERAL"), any(LocalDate.class), any(LocalDate.class), any(LocalDate.class), any(LocalDate.class), anyLong())).thenReturn(people);
        when(jdbc.update(contains("INSERT INTO app.payroll_period_members"), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), any(), any())).thenReturn(1);
    }

    private void stubPeriodRow() {
        when(jdbc.queryForMap("SELECT * FROM app.payroll_periods WHERE id=?", 101L)).thenReturn(periodRow());
    }

    private Map<String, Object> periodRow() {
        return Map.of("period_start", START, "period_end_exclusive", START.plusMonths(1),
                "version", 0L, "configuration_revision", 0L);
    }

    private Map<String, Object> person(String role, String policy, boolean included) {
        Map<String, Object> person = new HashMap<>();
        person.put("id", 2L); person.put("username", "member"); person.put("full_name", "Member");
        person.put("team_id", 3L); person.put("team_name", "Current team"); person.put("role", role);
        person.put("policy", policy); person.put("included", included);
        return person;
    }

    private void verifyMemberInsert(String policy, BigDecimal base, boolean included, String note) {
        verify(jdbc).update(contains("INSERT INTO app.payroll_period_members"), eq(101L), eq(2L), eq(3L),
                eq("Current team"), eq("member"), eq("Member"), anyString(), eq(1L),
                eq(policy), eq(base), eq(included), eq(note));
    }
}
