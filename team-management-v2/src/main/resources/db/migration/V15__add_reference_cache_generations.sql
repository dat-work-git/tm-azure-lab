CREATE TABLE app.reference_cache_generation (
    cache_name VARCHAR(50) PRIMARY KEY,
    generation BIGINT NOT NULL DEFAULT 1 CHECK (generation > 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO app.reference_cache_generation (cache_name)
VALUES ('TEAM_OPTIONS'), ('SHIFT_DEFINITIONS');

CREATE OR REPLACE FUNCTION app.bump_reference_cache_generation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    UPDATE app.reference_cache_generation
    SET generation = generation + 1,
        updated_at = CURRENT_TIMESTAMP
    WHERE cache_name = TG_ARGV[0];

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Missing reference cache generation row for %', TG_ARGV[0];
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_teams_reference_cache_generation
AFTER INSERT OR UPDATE OR DELETE ON app.teams
FOR EACH ROW EXECUTE FUNCTION app.bump_reference_cache_generation('TEAM_OPTIONS');

CREATE TRIGGER trg_shift_definitions_reference_cache_generation
AFTER INSERT OR UPDATE OR DELETE ON app.shift_definitions
FOR EACH ROW EXECUTE FUNCTION app.bump_reference_cache_generation('SHIFT_DEFINITIONS');
