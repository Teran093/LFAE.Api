package com.lfae.api.models.entities;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/** What a consent allows. Stored in lowercase ('church_contact'); a new one needs its own target column. */
public enum ConsentPurpose {
    CHURCH_CONTACT;

    // Also the JSON value, both ways: the API answers "church_contact" and accepts only lowercase
    @JsonValue
    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ConsentPurpose fromDbValue(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
