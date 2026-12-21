ALTER TABLE app.users DROP CONSTRAINT ck_users_role;
ALTER TABLE app.users ADD CONSTRAINT ck_users_role
    CHECK (role IN ('SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN', 'LEADER', 'USER'));

ALTER TABLE app.users DROP CONSTRAINT ck_users_team_scope;
ALTER TABLE app.users ADD CONSTRAINT ck_users_team_scope CHECK (
    (role IN ('LEADER', 'USER') AND team_id IS NOT NULL)
    OR role = 'ADMIN'
    OR (role IN ('SYSTEM_ADMIN', 'DIRECTOR') AND team_id IS NULL)
);

ALTER TABLE app.teams ADD COLUMN leader_user_id BIGINT;
ALTER TABLE app.teams ADD CONSTRAINT fk_teams_leader_user
    FOREIGN KEY (leader_user_id) REFERENCES app.users(id) ON DELETE RESTRICT;

UPDATE app.teams t
SET leader_user_id = u.id
FROM app.users u
WHERE u.team_id = t.id AND u.role = 'LEADER' AND u.status = 'ACTIVE';

CREATE UNIQUE INDEX uq_teams_leader_user
    ON app.teams(leader_user_id) WHERE leader_user_id IS NOT NULL;

ALTER TABLE app.contracts DROP CONSTRAINT ck_contract_owner_role_at_close;
ALTER TABLE app.contracts ADD CONSTRAINT ck_contract_owner_role_at_close
    CHECK (owner_role_at_close IS NULL OR owner_role_at_close IN ('LEADER', 'USER', 'ADMIN'));

ALTER TABLE app.payroll_period_members DROP CONSTRAINT ck_payroll_member_role;
ALTER TABLE app.payroll_period_members ADD CONSTRAINT ck_payroll_member_role
    CHECK (role_snapshot IN ('SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN', 'LEADER', 'USER'));
