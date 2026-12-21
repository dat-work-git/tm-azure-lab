-- Keep legacy deposits intact; new/changed deposits are restricted to 1 or 1.5 in the service.
ALTER TABLE app.contracts DROP CONSTRAINT ck_contract_month_deposit;
ALTER TABLE app.contracts ADD CONSTRAINT ck_contract_month_deposit CHECK (
    deposit_type <> 'MONTH' OR deposit = 1.5 OR (deposit = TRUNC(deposit) AND deposit BETWEEN 1 AND 12)
);
