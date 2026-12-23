CREATE TABLE exercise_customizations (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    exercise_id VARCHAR(40) NOT NULL,
    content     VARCHAR(60000) NOT NULL,
    updated_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_custom_user_exercise UNIQUE (user_id, exercise_id)
);

CREATE TABLE exercise_photos (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    exercise_id VARCHAR(40) NOT NULL,
    data        BYTEA NOT NULL,
    created_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_photos_user_exercise ON exercise_photos (user_id, exercise_id, created_at);
