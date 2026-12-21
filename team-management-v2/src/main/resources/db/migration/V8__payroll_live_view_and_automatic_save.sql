-- A scheduled save has no human actor. Keep that distinction instead of impersonating an admin.
ALTER TABLE app.payroll_periods ALTER COLUMN created_by DROP NOT NULL;
ALTER TABLE app.payroll_periods ALTER COLUMN updated_by DROP NOT NULL;
ALTER TABLE app.payroll_period_members ALTER COLUMN updated_by DROP NOT NULL;
ALTER TABLE app.payroll_calculation_runs ALTER COLUMN calculated_by DROP NOT NULL;
ALTER TABLE app.payroll_periods ADD COLUMN automatically_saved_at TIMESTAMPTZ;

-- Preserve previously saved historical periods; do not recalculate them during rollout.
UPDATE app.payroll_periods p SET automatically_saved_at = r.calculated_at
FROM app.payroll_calculation_runs r
WHERE r.id = p.current_run_id
  AND p.period_end_exclusive <= (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh')::DATE;
