package com.lfae.api.models.entities;

import java.util.Locale;

/** What an activity log line records. Stored in lowercase ('login_rejected'), as the activity_log table requires. */
public enum ActivityAction {
    CREATE, UPDATE, DELETE, RESTORE, PURGE, LOGIN, LOGIN_REJECTED, LOGOUT, ROLE_CHANGE, DEACTIVATE, ACTIVATE, SESSIONS_REVOKE, GOOGLE_UNLINK;

    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ActivityAction fromDbValue(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
