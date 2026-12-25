-- =============================================================================
--   ACTIVITY LOG: making a language the default has its own action
-- =============================================================================
-- Languages used 'update' for every change, so the log couldn't say what happened. Turning one on or
-- off now uses 'activate' and 'deactivate'. Older lines stay as they are: what changed wasn't stored
ALTER TABLE activity_log
    DROP CONSTRAINT chk_activity_action,
    ADD CONSTRAINT chk_activity_action
        CHECK (action IN ('create', 'update', 'delete', 'restore', 'purge',
                          'login', 'login_rejected', 'logout',
                          'role_change', 'deactivate', 'activate',
                          'sessions_revoke', 'google_unlink', 'default_change'));
