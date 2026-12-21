ALTER TABLE app.users
    ADD COLUMN auth_version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE app.contracts
    ADD COLUMN owner_role_at_close VARCHAR(20),
    ADD COLUMN role_snapshot_source VARCHAR(30),
    ADD COLUMN role_snapshotted_at TIMESTAMPTZ;

ALTER TABLE app.contracts
    ADD CONSTRAINT ck_contract_owner_role_at_close
        CHECK (owner_role_at_close IS NULL OR owner_role_at_close IN ('LEADER', 'USER'));

ALTER TABLE app.contracts
    ADD CONSTRAINT ck_contract_role_snapshot_source
        CHECK (role_snapshot_source IS NULL OR role_snapshot_source IN ('CAPTURED', 'VERIFIED_LEGACY'));

CREATE INDEX idx_contracts_closed_date_status_id
    ON app.contracts (closed_date, status, id);
