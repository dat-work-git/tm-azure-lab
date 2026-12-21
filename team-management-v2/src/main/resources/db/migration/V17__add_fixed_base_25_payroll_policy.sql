ALTER TABLE app.payroll_period_members DROP CONSTRAINT ck_payroll_member_policy;
ALTER TABLE app.payroll_period_members ADD CONSTRAINT ck_payroll_member_policy
    CHECK (policy IS NULL OR policy IN (
        'DEPARTMENT_HEAD', 'LEADER', 'PERCENT_60', 'PERCENT_50', 'PERCENT_45', 'BASE_PLUS_30', 'BASE_PLUS_25'
    ));
