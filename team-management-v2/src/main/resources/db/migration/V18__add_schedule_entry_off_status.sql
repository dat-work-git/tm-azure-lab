ALTER TABLE app.schedule_entries
    ADD COLUMN IF NOT EXISTS is_off BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS off_changed_by_user_id BIGINT NULL,
    ADD COLUMN IF NOT EXISTS off_changed_at TIMESTAMPTZ NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_schedule_entries_off_changed_by_user'
          AND conrelid = 'app.schedule_entries'::regclass
    ) THEN
        ALTER TABLE app.schedule_entries
            ADD CONSTRAINT fk_schedule_entries_off_changed_by_user
            FOREIGN KEY (off_changed_by_user_id) REFERENCES app.users(id) ON DELETE SET NULL;
    END IF;
END;
$$;
