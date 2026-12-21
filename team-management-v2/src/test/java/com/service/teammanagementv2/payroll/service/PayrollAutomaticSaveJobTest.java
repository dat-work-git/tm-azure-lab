package com.service.teammanagementv2.payroll.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.*;
import java.util.Map;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PayrollAutomaticSaveJobTest {
    @Test
    void retriesExpiredPeriodsAfterRestartAndOneFailureDoesNotStopOtherPeriods() {
        PayrollService service = mock(PayrollService.class);
        when(service.periodsDueForAutomaticSave()).thenReturn(List.of(1L,2L,3L));
        when(service.saveAutomatically(1L)).thenThrow(new com.service.teammanagementv2.common.exception.BusinessException(
                com.service.teammanagementv2.common.exception.ErrorCode.PAYROLL_CONFIG_INCOMPLETE));
        when(service.saveAutomatically(2L)).thenReturn(true);
        new PayrollAutomaticSaveJob(service).saveExpiredPeriods();
        verify(service).saveAutomatically(3L);
        verify(service).ensureAutomaticCurrentPeriod();
    }

    @Test
    void duePeriodQueryUsesVietnameseMidnightAndNotHostTimezone() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PayrollService service = new PayrollService(jdbc,null,null,null,Clock.fixed(Instant.parse("2026-11-05T17:00:00Z"),ZoneOffset.UTC));
        service.periodsDueForAutomaticSave();
        verify(jdbc).queryForList(contains("EXTRACT(DAY FROM period_start)=6"),eq(Long.class),eq(LocalDate.of(2026,11,6)));
    }

    @Test
    void alreadySavedAndNotYetExpiredPeriodsAreNoOps() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PayrollService service = new PayrollService(jdbc,null,null,null,Clock.fixed(Instant.parse("2026-11-05T16:59:59Z"),ZoneOffset.UTC));
        when(jdbc.queryForMap(contains("FOR UPDATE"),eq(1L))).thenReturn(Map.of("period_start",LocalDate.of(2026,10,6),"period_end_exclusive",LocalDate.of(2026,11,6)));
        when(jdbc.queryForMap(contains("FOR UPDATE"),eq(2L))).thenReturn(Map.of("period_start",LocalDate.of(2026,9,6),"period_end_exclusive",LocalDate.of(2026,10,6),"automatically_saved_at",Instant.EPOCH));
        assertThat(service.saveAutomatically(1L)).isFalse();
        assertThat(service.saveAutomatically(2L)).isFalse();
        verify(jdbc,never()).update(anyString(),any(Object[].class));
    }

    @Test
    void legacyTenthBasedPeriodsAreNotAutomaticallySavedAgain() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PayrollService service = new PayrollService(jdbc,null,null,null,Clock.fixed(Instant.parse("2026-11-06T00:00:00Z"),ZoneOffset.UTC));
        when(jdbc.queryForMap(contains("FOR UPDATE"),eq(3L))).thenReturn(Map.of("period_start",LocalDate.of(2026,9,10),"period_end_exclusive",LocalDate.of(2026,10,10)));
        assertThat(service.saveAutomatically(3L)).isFalse();
        verify(jdbc,never()).update(anyString(),any(Object[].class));
    }
}
