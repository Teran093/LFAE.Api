-- =============================================================================
--   ACTIVITY LOG: publishing an event, and taking it off the website
-- =============================================================================
ALTER TABLE activity_log
    DROP CONSTRAINT chk_activity_action,
    ADD CONSTRAINT chk_activity_action
        CHECK (action IN ('create', 'update', 'delete', 'restore', 'purge',
                          'login', 'login_rejected', 'logout',
                          'role_change', 'deactivate', 'activate',
                          'sessions_revoke', 'google_unlink', 'default_change',
                          'publish', 'unpublish'));
