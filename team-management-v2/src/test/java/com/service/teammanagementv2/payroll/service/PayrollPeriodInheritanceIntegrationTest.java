package com.service.teammanagementv2.payroll.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import com.service.teammanagementv2.payroll.dto.PayrollDtos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.core.io.ClassPathResource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.io.ByteArrayInputStream;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Opt-in PostgreSQL verification. Every fixture and payroll run is rolled back. */
@EnabledIfEnvironmentVariable(named = "PAYROLL_INTEGRATION_TESTS", matches = "true")
class PayrollPeriodInheritanceIntegrationTest {
    @Test
    void postgresInheritsMonthlySettingsAndPreservesHistoricalSalary() {
        String url = System.getenv("PAYROLL_TEST_DB_URL");
        assertThat(url).startsWith("jdbc:postgresql://localhost:");
        DriverManagerDataSource datasource = new DriverManagerDataSource(url,
                System.getenv("PAYROLL_TEST_DB_USERNAME"), System.getenv("PAYROLL_TEST_DB_PASSWORD"));
        JdbcTemplate jdbc = new JdbcTemplate(datasource);
        TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(datasource));
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly();
            // Exercise new DDL on the local database without leaving schema or fixture changes behind.
            if (!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM pg_constraint WHERE conname='ck_payroll_period_start' AND conrelid='app.payroll_periods'::regclass)", Boolean.class))) {
                ScriptUtils.executeSqlScript(DataSourceUtils.getConnection(datasource), new ClassPathResource("db/migration/V11__payroll_cycle_sixth.sql"));
            }
            ScriptUtils.executeSqlScript(DataSourceUtils.getConnection(datasource), new ClassPathResource("db/migration/V12__allow_one_and_half_month_deposit.sql"));
            Long adminId = jdbc.queryForObject("""
                    INSERT INTO app.users(username,password_hash,full_name,role)
                    VALUES('payroll.inheritance.test.admin','not-a-login-hash','Payroll integration test','ADMIN') RETURNING id
                    """, Long.class);
            CurrentUser admin = new CurrentUser(adminId, "payroll.inheritance.test.admin", UserRole.ADMIN, null);
            Long teamId = jdbc.queryForObject("""
                    INSERT INTO app.teams(code,name) VALUES('PAYROLL-INHERITANCE-TEST','Payroll integration test') RETURNING id
                    """, Long.class);
            Long fixed = insertUser(jdbc, teamId, "fixed");
            Long excluded = insertUser(jdbc, teamId, "excluded");
            Long promoted = insertUser(jdbc, teamId, "promoted");
            Long returning = insertUser(jdbc, teamId, "returning");
            Long legacyPeriodId = jdbc.queryForObject("INSERT INTO app.payroll_periods(period_start,period_end_exclusive,created_by,updated_by) VALUES('2099-10-10','2099-11-10',?,?) RETURNING id", Long.class, adminId, adminId);
            jdbc.update("INSERT INTO app.payroll_period_members(period_id,user_id,username_snapshot,full_name_snapshot,role_snapshot,policy,included,updated_by) VALUES(?,?,'legacy-fixed','Legacy fixed','USER','PERCENT_45',TRUE,?)", legacyPeriodId, fixed, adminId);
            Long sourceContractId = jdbc.queryForObject("""
                    INSERT INTO app.contracts(owner_user_id,team_id,created_by,updated_by,address,closed_date,
                        room_price,deposit_type,deposit,contract_duration,commission,discount_amount,owner_role_at_close)
                    VALUES(?,?,?,?,'Payroll integration source','2099-10-06',10000000,'MONTH',1.5,12,10,0,'USER')
                    RETURNING id
                    """, Long.class, fixed, teamId, adminId, adminId);
            PayrollService octoberService = serviceAt(jdbc, "2099-10-06T05:00:00Z");
            var october = octoberService.ensureCurrentPeriod(admin);
            assertThat(member(octoberService.configuration(admin, october.getId()), fixed).getPolicy()).isEqualTo("PERCENT_45");
            assertThat(jdbc.queryForObject("SELECT period_start FROM app.payroll_periods WHERE id=?", LocalDate.class, legacyPeriodId)).isEqualTo(LocalDate.of(2099,10,10));
            // Keep these fixtures independent of whatever demo policies exist in the local database.
            jdbc.update("UPDATE app.payroll_period_members SET included=FALSE WHERE period_id=?", october.getId());
            update(octoberService, admin, october.getId(), adminId, "DEPARTMENT_HEAD", null, true);
            update(octoberService, admin, october.getId(), fixed, "BASE_PLUS_30", "4800000.00", true);
            update(octoberService, admin, october.getId(), excluded, "PERCENT_45", null, false);
            update(octoberService, admin, october.getId(), promoted, "PERCENT_50", null, true);
            update(octoberService, admin, october.getId(), returning, "PERCENT_60", null, true);
            var oldConfiguration = octoberService.configuration(admin, october.getId());
            var live = octoberService.preview(admin, october.getId(), 0, 20, teamId, fixed);
            assertThat(live.getPage().getContent()).hasSize(1);
            assertThat(live.getPage().getContent().getFirst().getTotalSalary()).isEqualTo("2700000.00");
            assertThat(live.getSummary().getRun()).isNull();
            jdbc.update("UPDATE app.contracts SET closed_date='2099-11-05' WHERE id=?", sourceContractId);
            assertThat(octoberService.preview(admin, october.getId(), 0, 20, teamId, fixed).getSummary().getDealCount()).isEqualTo(1);
            jdbc.update("UPDATE app.contracts SET closed_date='2099-11-06' WHERE id=?", sourceContractId);
            assertThat(octoberService.preview(admin, october.getId(), 0, 20, teamId, fixed).getSummary().getDealCount()).isZero();
            jdbc.update("UPDATE app.contracts SET closed_date='2099-10-06' WHERE id=?", sourceContractId);
            assertThat(octoberService.runs(admin, october.getId())).isEmpty();
            octoberService.preview(admin, october.getId(), 0, 20, null, null);
            assertThat(octoberService.runs(admin, october.getId())).isEmpty();
            assertThat(octoberService.previewContracts(admin, october.getId(), fixed, 0, 20).getContent())
                    .extracting(PayrollDtos.ContractSourceResponse::getContractId).containsExactly(sourceContractId);
            var oldRun = octoberService.calculate(admin, october.getId(), oldConfiguration.getPeriod().getVersion());
            Long oldItemId = jdbc.queryForObject("SELECT id FROM app.payroll_items WHERE run_id=? AND user_id=?",
                    Long.class, oldRun.getId(), fixed);
            assertThat(octoberService.item(admin, oldItemId).getTotalSalary()).isEqualTo("2700000.00");
            assertCalculatedPayrollCanBeRead(octoberService, admin, october.getId(), oldRun.getId(),
                    teamId, fixed, promoted, returning, oldItemId, sourceContractId);
            assertThat(octoberService.sourceStatus(admin, october.getId()).isChanged()).isFalse();
            assertThat(octoberService.items(admin, october.getId(), oldRun.getId(), Integer.MAX_VALUE, 20, null, null).getContent()).isEmpty();
            assertThat(octoberService.contracts(admin, oldItemId, Integer.MAX_VALUE, 20).getContent()).isEmpty();
            jdbc.update("UPDATE app.contracts SET room_price=20000000,version=version+1 WHERE id=?", sourceContractId);
            assertThat(octoberService.preview(admin, october.getId(), 0, 20, null, fixed).getPage().getContent().getFirst().getTotalSalary())
                    .isEqualTo("3000000.00");
            assertThat(octoberService.item(admin, oldItemId).getTotalSalary()).isEqualTo("2700000.00");
            assertThat(octoberService.sourceStatus(admin, october.getId()).isChanged()).isTrue();
            jdbc.update("UPDATE app.contracts SET room_price=600000000,version=version+1 WHERE id=?", sourceContractId);
            var middleTierRun = octoberService.calculate(admin, october.getId(), octoberService.configuration(admin, october.getId()).getPeriod().getVersion());
            var middleHead = octoberService.items(admin, october.getId(), middleTierRun.getId(), 0, 20, null, adminId).getContent().getFirst();
            assertThat(middleHead.getHeadTier()).isEqualTo("FROM_50M_TO_UNDER_100M");
            assertThat(middleHead.getHeadCommissionRate()).isEqualTo("0.09600");
            assertThat(middleHead.getTotalSalary()).isEqualTo("5760000.00");
            jdbc.update("UPDATE app.contracts SET room_price=1500000000,version=version+1 WHERE id=?", sourceContractId);
            var upperTierRun = octoberService.calculate(admin, october.getId(), octoberService.configuration(admin, october.getId()).getPeriod().getVersion());
            var upperHead = octoberService.items(admin, october.getId(), upperTierRun.getId(), 0, 20, null, adminId).getContent().getFirst();
            assertThat(upperHead.getHeadCommissionRate()).isEqualTo("0.12000");
            assertThat(upperHead.getTotalSalary()).isEqualTo("18000000.00");
            jdbc.update("UPDATE app.contracts SET room_price=10000000,version=version+1 WHERE id=?", sourceContractId);

            // Exactly midnight Vietnam, not the DB/server timezone; retrying must not add another run.
            assertThat(serviceAt(jdbc, "2099-11-05T16:59:59Z").saveAutomatically(october.getId())).isFalse();
            PayrollService boundaryService = serviceAt(jdbc, "2099-11-05T17:00:00Z");
            jdbc.update("UPDATE app.payroll_period_members SET policy=NULL WHERE period_id=? AND user_id=?", october.getId(), fixed);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> boundaryService.saveAutomatically(october.getId()))
                    .isInstanceOf(com.service.teammanagementv2.common.exception.BusinessException.class);
            assertThat(octoberService.runs(admin, october.getId())).hasSize(3);
            assertThat(octoberService.configuration(admin, october.getId()).getPeriod().getAutomaticallySavedAt()).isNull();
            jdbc.update("UPDATE app.payroll_period_members SET policy='BASE_PLUS_30' WHERE period_id=? AND user_id=?", october.getId(), fixed);
            assertThat(boundaryService.saveAutomatically(october.getId())).isTrue();
            assertThat(boundaryService.saveAutomatically(october.getId())).isFalse();
            assertThat(octoberService.runs(admin, october.getId())).hasSize(4);
            assertThat(octoberService.configuration(admin, october.getId()).getPeriod().getAutomaticallySavedAt())
                    .isEqualTo(Instant.parse("2099-11-05T17:00:00Z"));

            jdbc.update("UPDATE app.users SET role='LEADER' WHERE id=?", promoted);
            jdbc.update("UPDATE app.users SET status='INACTIVE' WHERE id=?", returning);
            Long newcomer = insertUser(jdbc, teamId, "newcomer");
            PayrollService novemberService = serviceAt(jdbc, "2099-11-05T17:00:00Z");
            var november = novemberService.ensureCurrentPeriod(admin);
            assertThat(november.getPeriodStart()).isEqualTo(LocalDate.of(2099, 11, 6));
            assertThat(november.getPeriodEndExclusive()).isEqualTo(LocalDate.of(2099, 12, 6));
            assertThat(november.getCurrentRunId()).isNull();
            var configuration = novemberService.configuration(admin, november.getId());
            assertThat(member(configuration, fixed).getBaseSalaryInput()).isEqualTo("4800000.00");
            assertThat(member(configuration, fixed).isIncluded()).isTrue();
            assertThat(member(configuration, excluded).getPolicy()).isEqualTo("PERCENT_45");
            assertThat(member(configuration, excluded).isIncluded()).isFalse();
            assertThat(member(configuration, promoted).getPolicy()).isNull();
            assertThat(member(configuration, promoted).isIncluded()).isFalse();
            assertThat(member(configuration, newcomer).getPolicy()).isNull();
            assertThat(configuration.getMembers()).noneMatch(member -> member.getUserId().equals(returning));

            update(novemberService, admin, november.getId(), fixed, "BASE_PLUS_30", "6000000.00", true);
            long updatedVersion = novemberService.configuration(admin, november.getId()).getPeriod().getVersion();
            assertThat(novemberService.ensureCurrentPeriod(admin).getId()).isEqualTo(november.getId());
            assertThat(novemberService.ensureCurrentPeriod(admin).getVersion()).isEqualTo(updatedVersion);
            assertThat(member(novemberService.configuration(admin, november.getId()), fixed).getBaseSalaryInput())
                    .isEqualTo("6000000.00");
            assertThat(member(octoberService.configuration(admin, october.getId()), fixed).getBaseSalaryInput())
                    .isEqualTo("4800000.00");
            assertThat(octoberService.item(admin, oldItemId).getTotalSalary()).isEqualTo("2700000.00");
            assertThat(octoberService.runs(admin, october.getId())).hasSize(4);

            // The employee missed November; use their own nearest earlier configuration in December.
            jdbc.update("UPDATE app.users SET status='ACTIVE' WHERE id=?", returning);
            PayrollService decemberService = serviceAt(jdbc, "2099-12-06T05:00:00Z");
            assertThat(decemberService.periodsDueForAutomaticSave()).doesNotContain(legacyPeriodId);
            decemberService.ensureAutomaticCurrentPeriod();
            var december = decemberService.ensureCurrentPeriod(admin);
            assertThat(jdbc.queryForMap("SELECT created_by FROM app.payroll_periods WHERE id=?", december.getId()).get("created_by")).isNull();
            var decemberConfiguration = decemberService.configuration(admin, december.getId());
            assertThat(member(decemberConfiguration, fixed).getBaseSalaryInput()).isEqualTo("6000000.00");
            assertThat(member(decemberConfiguration, returning).getPolicy()).isEqualTo("PERCENT_60");
            assertThat(member(decemberConfiguration, returning).isIncluded()).isTrue();
        });
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app.users WHERE username LIKE 'payroll.inheritance.test.%'", Long.class))
                .isZero();
    }

    private Long insertUser(JdbcTemplate jdbc, Long teamId, String suffix) {
        return jdbc.queryForObject("""
                INSERT INTO app.users(team_id,username,password_hash,full_name,role)
                VALUES(?,?,'not-a-login-hash',?,'USER') RETURNING id
                """, Long.class, teamId, "payroll.inheritance.test." + suffix, "Payroll test " + suffix);
    }

    private void assertCalculatedPayrollCanBeRead(PayrollService service, CurrentUser admin, Long periodId,
                                                  Long runId, Long teamId, Long fixed, Long promoted,
                                                  Long returning, Long fixedItemId, Long sourceContractId) {
        assertThat(service.summary(admin, periodId, runId).getItems())
                .extracting(PayrollDtos.ItemResponse::getUserId).contains(fixed, promoted, returning);
        assertThat(service.items(admin, periodId, runId, 0, 20, teamId, fixed).getContent())
                .extracting(PayrollDtos.ItemResponse::getUserId).containsExactly(fixed);

        CurrentUser leader = new CurrentUser(promoted, "payroll.inheritance.test.promoted", UserRole.LEADER, teamId);
        assertThat(service.summary(leader, periodId, runId).getItems())
                .extracting(PayrollDtos.ItemResponse::getUserId).containsExactlyInAnyOrder(fixed, promoted, returning);
        var firstPage = service.items(leader, periodId, runId, 0, 1, null, null);
        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(3);
        assertThat(firstPage.getContent()).hasSize(1);
        assertThat(service.items(leader, periodId, runId, 0, 20, Long.MAX_VALUE, null).getContent()).isEmpty();

        CurrentUser employee = new CurrentUser(fixed, "payroll.inheritance.test.fixed", UserRole.USER, teamId);
        var summary = service.summary(employee, periodId, runId);
        assertThat(summary.getItems()).extracting(PayrollDtos.ItemResponse::getUserId).containsExactly(fixed);
        assertThat(summary.getTotalSalary()).isEqualTo("2700000.00");
        assertThat(summary.getRevenue()).isEqualTo("1000000.00");
        assertThat(summary.getDealCount()).isEqualTo(1);
        assertThat(summary.getItems().getFirst().getTeamRevenue()).isNull();
        assertThat(summary.getItems().getFirst().getDepartmentRevenueBasis()).isNull();
        assertThat(service.items(employee, periodId, runId, 0, 20, null, returning).getContent()).isEmpty();
        for (CurrentUser reader : java.util.List.of(admin, leader, employee)) {
            assertThat(service.contracts(reader, fixedItemId, 0, 20).getContent())
                    .extracting(PayrollDtos.ContractSourceResponse::getContractId).containsExactly(sourceContractId);
        }
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(
                service.export(employee, periodId, runId, null, null)))) {
            assertThat(workbook.getSheetAt(0).getLastRowNum()).isEqualTo(1);
            assertThat(workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue())
                    .isEqualTo("payroll.inheritance.test.fixed");
        } catch (java.io.IOException error) {
            throw new AssertionError("Exported payroll workbook must be readable", error);
        }
    }

    private PayrollService serviceAt(JdbcTemplate jdbc, String now) {
        return new PayrollService(jdbc, new RevenueCalculator(), new PayrollCalculator(), mock(AuditService.class),
                Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
    }

    private void update(PayrollService service, CurrentUser admin, Long periodId, Long userId,
                        String policy, String base, boolean included) {
        PayrollDtos.MemberUpdateRequest request = new PayrollDtos.MemberUpdateRequest();
        request.setPolicy(policy); request.setBaseSalaryInput(base); request.setIncluded(included);
        request.setExpectedVersion(service.configuration(admin, periodId).getPeriod().getVersion());
        service.updateMember(admin, periodId, userId, request);
    }

    private PayrollDtos.MemberResponse member(PayrollDtos.ConfigurationResponse configuration, Long userId) {
        return configuration.getMembers().stream().filter(member -> member.getUserId().equals(userId)).findFirst().orElseThrow();
    }
}
