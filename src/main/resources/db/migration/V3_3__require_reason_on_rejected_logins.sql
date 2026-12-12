-- =============================================================================
--   ACTIVITY LOG: a rejected login always has a reason
-- =============================================================================
-- V3_1's check let a 'login_rejected' line with no reason through: "reason IN (...)" is unknown,
-- not false, when reason is NULL, and a CHECK only refuses false. Found by the repository tests
ALTER TABLE activity_log
    DROP CONSTRAINT chk_activity_reason;

ALTER TABLE activity_log
    ADD CONSTRAINT chk_activity_reason
        CHECK ((action = 'login_rejected'
                    AND reason IS NOT NULL
                    AND reason IN ('not_registered', 'deactivated',
                                   'email_unverified', 'account_mismatch'))
            OR (action <> 'login_rejected' AND reason IS NULL));
