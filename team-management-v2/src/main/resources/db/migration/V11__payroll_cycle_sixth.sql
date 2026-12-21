-- New cycles run from the sixth through the fifth of the following month.
-- Keep legacy tenth-based periods and their saved calculations unchanged.
-- The application only creates sixth-based periods and only auto-saves those.
ALTER TABLE app.payroll_periods DROP CONSTRAINT ck_payroll_period_tenth;
ALTER TABLE app.payroll_periods ADD CONSTRAINT ck_payroll_period_start
    CHECK (EXTRACT(DAY FROM period_start) IN (6, 10));
