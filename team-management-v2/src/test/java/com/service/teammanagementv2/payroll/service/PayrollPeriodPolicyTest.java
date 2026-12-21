package com.service.teammanagementv2.payroll.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PayrollPeriodPolicyTest {
    @Test
    void sixthStartsNewPeriodAndFifthBelongsToPreviousPeriod() {
        assertEquals(LocalDate.of(2026, 9, 6), PayrollPeriodPolicy.startFor(LocalDate.of(2026, 10, 5)));
        assertEquals(LocalDate.of(2026, 10, 6), PayrollPeriodPolicy.startFor(LocalDate.of(2026, 10, 6)));
        assertEquals(LocalDate.of(2026, 10, 6), PayrollPeriodPolicy.endExclusive(LocalDate.of(2026, 9, 6)));
    }

    @Test
    void periodRangeHandlesFebruaryAndYearBoundary() {
        assertEquals(LocalDate.of(2024, 3, 6), PayrollPeriodPolicy.endExclusive(LocalDate.of(2024, 2, 6)));
        assertEquals(LocalDate.of(2027, 1, 6), PayrollPeriodPolicy.endExclusive(LocalDate.of(2026, 12, 6)));
    }

    @Test
    void convertsJdbcDateValuesReturnedByQueryForMap() {
        LocalDate expected = LocalDate.of(2026, 10, 6);
        assertEquals(expected, PayrollService.asLocalDate(java.sql.Date.valueOf(expected)));
        assertEquals(expected, PayrollService.asLocalDate(expected));
    }
}
