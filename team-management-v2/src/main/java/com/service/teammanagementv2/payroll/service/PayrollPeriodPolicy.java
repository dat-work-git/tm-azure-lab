package com.service.teammanagementv2.payroll.service;

import java.time.LocalDate;
import java.time.ZoneId;

public final class PayrollPeriodPolicy {
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private PayrollPeriodPolicy() { }

    public static LocalDate startFor(LocalDate date) {
        LocalDate sixth = date.withDayOfMonth(6);
        return date.isBefore(sixth) ? sixth.minusMonths(1) : sixth;
    }

    public static LocalDate endExclusive(LocalDate start) {
        return start.plusMonths(1);
    }
}
