ALTER TABLE app.contracts
    ADD COLUMN commission_collected BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN commission_collection_updated_at TIMESTAMPTZ,
    ADD COLUMN commission_collection_updated_by BIGINT REFERENCES app.users(id),
    ADD COLUMN note VARCHAR(500);
