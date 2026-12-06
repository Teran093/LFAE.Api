package com.lfae.api.models.entities;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/** What a dashboard user can do. Stored in lowercase ('owner'), as the users table requires. */
public enum Role {
    OWNER, EDITOR, CONTRIBUTOR;

    // Also the JSON value, both ways: the API answers "owner" and accepts only lowercase values
    @JsonValue
    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Role fromDbValue(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
