CREATE TABLE app_user (
    id UUID PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(16) NOT NULL,
    totp_secret_enc VARCHAR(512),
    totp_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    last_totp_step BIGINT,
    failed_attempts INTEGER NOT NULL DEFAULT 0,
    locked_until TIMESTAMP WITH TIME ZONE,
    last_login_at TIMESTAMP WITH TIME ZONE,
    demo_reset_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE recovery_code (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    code_hash VARCHAR(255) NOT NULL,
    used_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_recovery_code_user_id ON recovery_code(user_id);

CREATE TABLE user_session (
    id VARCHAR(128) PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    fully_authenticated BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_accessed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_user_session_user_id ON user_session(user_id);
CREATE INDEX idx_user_session_expires_at ON user_session(expires_at);

CREATE TABLE book (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    title VARCHAR(255) NOT NULL,
    edition VARCHAR(128),
    demo BOOLEAN NOT NULL DEFAULT FALSE,
    active_config_version INTEGER NOT NULL DEFAULT 1,
    last_unit_number INTEGER,
    last_page INTEGER,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_book_owner_id ON book(owner_id);

CREATE TABLE book_unit (
    id UUID PRIMARY KEY,
    book_id UUID NOT NULL REFERENCES book(id) ON DELETE CASCADE,
    number INTEGER NOT NULL,
    title VARCHAR(255) NOT NULL,
    page_from INTEGER NOT NULL,
    page_to INTEGER NOT NULL,
    storage_key VARCHAR(512) NOT NULL,
    size_bytes BIGINT NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    UNIQUE (book_id, number)
);

CREATE INDEX idx_book_unit_book_id ON book_unit(book_id);

CREATE TABLE book_media (
    id UUID PRIMARY KEY,
    book_id UUID NOT NULL REFERENCES book(id) ON DELETE CASCADE,
    media_key VARCHAR(128) NOT NULL,
    type VARCHAR(16) NOT NULL,
    label VARCHAR(255) NOT NULL,
    storage_key VARCHAR(512) NOT NULL,
    size_bytes BIGINT NOT NULL,
    duration_sec INTEGER,
    UNIQUE (book_id, media_key)
);

CREATE INDEX idx_book_media_book_id ON book_media(book_id);

CREATE TABLE book_config (
    id UUID PRIMARY KEY,
    book_id UUID NOT NULL REFERENCES book(id) ON DELETE CASCADE,
    version INTEGER NOT NULL,
    config JSONB NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
    UNIQUE (book_id, version)
);

CREATE INDEX idx_book_config_book_id ON book_config(book_id);

CREATE TABLE answer (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    book_id UUID NOT NULL REFERENCES book(id) ON DELETE CASCADE,
    field_id VARCHAR(128) NOT NULL,
    answer_value TEXT NOT NULL,
    is_correct BOOLEAN,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (user_id, book_id, field_id)
);

CREATE INDEX idx_answer_user_book ON answer(user_id, book_id);

CREATE TABLE exercise_check (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    book_id UUID NOT NULL REFERENCES book(id) ON DELETE CASCADE,
    exercise_id VARCHAR(128) NOT NULL,
    score INTEGER NOT NULL,
    max_score INTEGER NOT NULL,
    checked_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_exercise_check_lookup ON exercise_check(user_id, book_id, exercise_id, checked_at DESC);

CREATE TABLE pending_file_deletion (
    id UUID PRIMARY KEY,
    storage_key VARCHAR(512) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE backup_record (
    id UUID PRIMARY KEY,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
