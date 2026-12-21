package com.service.teammanagementv2.payroll.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

import java.time.Clock;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PayrollScopedQueriesTest {
    @Test
    void adminReadsCalculatedPayrollWithSeparatedAndTruePredicate() {
        assertQueries(new CurrentUser(1L, "admin", UserRole.ADMIN, null), null, null,
                20L, 20, 0L);
    }

    @Test
    void adminCountAndRowsUseTheSameAliasWhenFilteringByTeamAndUser() {
        assertQueries(new CurrentUser(1L, "admin", UserRole.ADMIN, null), 7L, 9L,
                20L, 7L, 9L, 20, 0L);
    }

    @Test
    void leaderCountAndRowsKeepTeamAndPersonalScope() {
        assertQueries(new CurrentUser(2L, "leader", UserRole.LEADER, 7L), null, null,
                20L, 7L, 2L, 20, 0L);
    }

    @Test
    void memberFilterCannotReplaceTheAuthenticatedUserScope() {
        assertQueries(new CurrentUser(3L, "member", UserRole.USER, 7L), null, 99L,
                20L, 3L, 99L, 20, 0L);
    }

    private void assertQueries(CurrentUser actor, Long teamId, Long userId, Object... expectedRowArguments) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForMap("SELECT * FROM app.payroll_periods WHERE id=?", 3L)).thenReturn(Map.of("id", 3L));
        when(jdbc.query(contains("WHERE id=? AND period_id=?"), any(ResultSetExtractor.class), eq(20L), eq(3L)))
                .thenReturn(Map.of("id", 20L));
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(1L);
        PayrollService service = new PayrollService(jdbc, mock(RevenueCalculator.class), mock(PayrollCalculator.class),
                mock(AuditService.class), Clock.systemUTC());

        service.items(actor, 3L, 20L, 0, 20, teamId, userId);

        ArgumentCaptor<String> rowSql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> rowArguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(rowSql.capture(), any(RowMapper.class), rowArguments.capture());
        assertThat(rowSql.getValue()).containsPattern("WHERE i\\.run_id=\\?\\s+AND\\s+")
                .doesNotContain("ANDTRUE", "ANDi.");
        assertThat(rowArguments.getValue()).containsExactly(expectedRowArguments);
        ArgumentCaptor<String> countSql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, atLeastOnce()).queryForObject(countSql.capture(), eq(Long.class), any(Object[].class));
        assertThat(countSql.getAllValues()).allSatisfy(sql ->
                assertThat(sql).contains("FROM app.payroll_items i WHERE i.run_id=? AND "));
    }
}
