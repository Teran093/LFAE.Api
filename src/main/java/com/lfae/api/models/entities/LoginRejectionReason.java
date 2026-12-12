package com.lfae.api.models.entities;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/** Why a Google login was refused. Only owners see it; the person is just told "no access". */
// A new value also needs its wording in LFAE.Client's activity-labels.ts (see CLAUDE.md)
public enum LoginRejectionReason {
    NOT_REGISTERED, DEACTIVATED, EMAIL_UNVERIFIED, ACCOUNT_MISMATCH;

    // Also the JSON value: the API answers "account_mismatch", as the table stores it
    @JsonValue
    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static LoginRejectionReason fromDbValue(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
