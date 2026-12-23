ALTER TABLE users ADD COLUMN weight_unit VARCHAR(2) NOT NULL DEFAULT 'LB';

ALTER TABLE workout_plans ADD COLUMN structure_hash VARCHAR(64);

CREATE TABLE lift_progress (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    exercise_id     VARCHAR(40) NOT NULL,
    weight_kg       DOUBLE PRECISION,
    sets            INTEGER NOT NULL,
    target_reps     INTEGER NOT NULL,
    reps_min        INTEGER NOT NULL,
    reps_max        INTEGER NOT NULL,
    baseline_sets   INTEGER NOT NULL,
    weight_week     DATE NOT NULL,
    progressed_week DATE,
    last_session_week DATE,
    last_hit        BOOLEAN NOT NULL,
    CONSTRAINT uq_lift_user_ex UNIQUE (user_id, exercise_id)
);

CREATE TABLE catch_up (
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    week_start   DATE NOT NULL,
    from_date    DATE NOT NULL,
    exercise_id  VARCHAR(40) NOT NULL,
    plan_json    VARCHAR(4000) NOT NULL,
    status       VARCHAR(12) NOT NULL,
    CONSTRAINT uq_catchup UNIQUE (user_id, week_start, from_date, exercise_id)
);
