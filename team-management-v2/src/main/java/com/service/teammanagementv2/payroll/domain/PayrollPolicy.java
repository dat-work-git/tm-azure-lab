package com.service.teammanagementv2.payroll.domain;

public enum PayrollPolicy {
    DEPARTMENT_HEAD,
    LEADER,
    PERCENT_60,
    PERCENT_50,
    PERCENT_45,
    BASE_PLUS_30,
    BASE_PLUS_25;

    public boolean requiresBaseSalary() {
        return this == BASE_PLUS_30 || this == BASE_PLUS_25;
    }
}
