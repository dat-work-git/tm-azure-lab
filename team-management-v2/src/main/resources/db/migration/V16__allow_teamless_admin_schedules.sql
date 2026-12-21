ALTER TABLE app.schedule_weeks ALTER COLUMN team_id DROP NOT NULL;

CREATE INDEX idx_schedule_weeks_unassigned_team_week
    ON app.schedule_weeks (week_start, user_id)
    WHERE team_id IS NULL;
