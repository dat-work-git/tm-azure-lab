CREATE INDEX idx_contracts_closed_date_status
    ON app.contracts (closed_date, status);

CREATE INDEX idx_contracts_team_closed_date_status
    ON app.contracts (team_id, closed_date, status);

CREATE INDEX idx_contracts_owner_closed_date_status
    ON app.contracts (owner_user_id, closed_date, status);
