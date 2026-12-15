CREATE TABLE users (
    id                    UUID PRIMARY KEY,
    username              VARCHAR(32)  NOT NULL UNIQUE,
    password_hash         VARCHAR(100) NOT NULL,
    security_question     VARCHAR(40)  NOT NULL,
    security_answer_hash  VARCHAR(100) NOT NULL,
    recovery_code_hash    VARCHAR(100) NOT NULL,
    token_version         INTEGER      NOT NULL,
    failed_logins         INTEGER      NOT NULL,
    locked_until          TIMESTAMP(6) WITH TIME ZONE,
    failed_recoveries     INTEGER      NOT NULL,
    recovery_locked_until TIMESTAMP(6) WITH TIME ZONE,
    created_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    display_name          VARCHAR(512),
    height_cm             VARCHAR(255),
    weight_kg             VARCHAR(255),
    age                   VARCHAR(255),
    sex                   VARCHAR(255),
    experience            VARCHAR(20),
    primary_goal          VARCHAR(20),
    secondary_goal        VARCHAR(20),
    split                 VARCHAR(20),
    timezone              VARCHAR(64),
    equipment             VARCHAR(1000),
    schedule              VARCHAR(200),
    plan_seed             INTEGER      NOT NULL,
    onboarded             BOOLEAN      NOT NULL
);

CREATE TABLE workout_plans (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    week_start  DATE NOT NULL,
    inputs_hash VARCHAR(64) NOT NULL,
    version     INTEGER NOT NULL,
    plan_json   VARCHAR(200000) NOT NULL,
    created_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_plan_user_week UNIQUE (user_id, week_start)
);

CREATE TABLE day_progress (
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day_date     DATE NOT NULL,
    status       VARCHAR(20) NOT NULL,
    slot_states  VARCHAR(200) NOT NULL,
    started_at   TIMESTAMP(6) WITH TIME ZONE,
    completed_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT uq_progress_user_day UNIQUE (user_id, day_date)
);

CREATE TABLE exercise_logs (
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    exercise_id  VARCHAR(40) NOT NULL,
    performed_on DATE NOT NULL,
    sets_desc    VARCHAR(400) NOT NULL,
    top_weight   DOUBLE PRECISION,
    total_volume DOUBLE PRECISION NOT NULL,
    hit_top      BOOLEAN NOT NULL,
    created_at   TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_logs_user_ex ON exercise_logs (user_id, exercise_id, created_at);
CREATE INDEX ix_logs_user_day ON exercise_logs (user_id, performed_on);
