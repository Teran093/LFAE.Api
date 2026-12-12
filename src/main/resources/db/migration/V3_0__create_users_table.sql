-- =============================================================================
--   DASHBOARD USERS
-- =============================================================================
-- Google only proves who someone is; this table decides who gets in and with which role
CREATE TABLE users (
    id             UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    email          VARCHAR(254) NOT NULL, -- lowercase; matched on the first login
    google_subject VARCHAR(255),          -- Google's stable account id ("sub"), set on the first login
    display_name   VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    last_login_at  TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL, -- no DEFAULT: the API sets it from its Clock
    created_by     UUID,                  -- empty only for the first owner, created by the system
    updated_at     TIMESTAMPTZ  NOT NULL,
    updated_by     UUID,
    CONSTRAINT uq_users_email
        UNIQUE (email),
    -- Several NULLs are allowed (users who haven't signed in yet), never the same id twice
    CONSTRAINT uq_users_google_subject
        UNIQUE (google_subject),
    CONSTRAINT fk_users_created_by
        FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT fk_users_updated_by
        FOREIGN KEY (updated_by) REFERENCES users (id),
    CONSTRAINT chk_users_email_lowercase
        CHECK (email = LOWER(email)),
    CONSTRAINT chk_users_display_name_not_empty
        CHECK (LENGTH(TRIM(display_name)) > 0),
    CONSTRAINT chk_users_role
        CHECK (role IN ('owner', 'editor', 'contributor'))
);
