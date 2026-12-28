package com.lfae.api.models.entities;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/** What an activity log line records. Stored in lowercase ('login_rejected'), as the activity_log table requires. */
// A new value also needs its sentence in LFAE.Client's activity-labels.ts (see CLAUDE.md)
public enum ActivityAction {
    CREATE, UPDATE, DELETE, RESTORE, PURGE, LOGIN, LOGIN_REJECTED, LOGOUT, ROLE_CHANGE, DEACTIVATE, ACTIVATE, SESSIONS_REVOKE, GOOGLE_UNLINK, DEFAULT_CHANGE,
    PUBLISH, UNPUBLISH;

    // Also the JSON value: the API answers "role_change", as the table stores it
    @JsonValue
    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ActivityAction fromDbValue(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
