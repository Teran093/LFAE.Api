-- =============================================================================
--   ACTIVITY LOG
-- =============================================================================
-- Who did what in the dashboard. Written only by the API; nobody can edit it
CREATE TABLE activity_log (
    id              BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at     TIMESTAMPTZ  NOT NULL,
    user_id         UUID,                 -- empty when the system did it, or on a rejected login
    attempted_email VARCHAR(254),         -- only on rejected logins
    action          VARCHAR(30)  NOT NULL,
    reason          VARCHAR(30),          -- only on rejected logins
    target_type     VARCHAR(30),
    target_id       VARCHAR(36),          -- text, not UUID: languages use their code ('es') as id
    target_name     VARCHAR(200),         -- the name it had at that moment
    -- No foreign key on target_id: the line must outlive a record deleted for good
    CONSTRAINT fk_activity_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_activity_action
        CHECK (action IN ('create', 'update', 'delete', 'restore', 'purge',
                          'login', 'login_rejected', 'logout',
                          'role_change', 'deactivate', 'activate',
                          'sessions_revoke', 'google_unlink')),
    CONSTRAINT chk_activity_reason
        CHECK ((action = 'login_rejected'
                    AND reason IN ('not_registered', 'deactivated',
                                   'email_unverified', 'account_mismatch'))
            OR (action <> 'login_rejected' AND reason IS NULL)),
    CONSTRAINT chk_activity_attempted_email
        CHECK (attempted_email IS NULL OR action = 'login_rejected'),
    -- A target is all three columns or none
    CONSTRAINT chk_activity_target
        CHECK ((target_type IS NULL AND target_id IS NULL AND target_name IS NULL)
            OR (target_type IS NOT NULL AND target_id IS NOT NULL AND target_name IS NOT NULL))
);

-- Newest first (the dashboard list) and older than 2 years (housekeeping)
CREATE INDEX ix_activity_occurred_at
    ON activity_log (occurred_at);

-- The "this user's activity" filter
CREATE INDEX ix_activity_user
    ON activity_log (user_id, occurred_at);
