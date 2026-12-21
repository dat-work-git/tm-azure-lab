-- FROM_50M_TO_UNDER_100M needs 22 characters; the original VARCHAR(20) rejected this valid tier.
ALTER TABLE app.payroll_items ALTER COLUMN head_tier TYPE VARCHAR(40);
