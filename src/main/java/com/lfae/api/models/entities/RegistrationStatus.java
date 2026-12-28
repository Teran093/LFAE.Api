package com.lfae.api.models.entities;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/** How people sign up for an event. NOT_NEEDED: there is no form, they just come. Stored in lowercase ('coming_soon'). */
public enum RegistrationStatus {
    NOT_NEEDED, COMING_SOON, OPEN, CLOSED;

    // Also the JSON value, both ways: the API answers "coming_soon" and accepts only lowercase
    @JsonValue
    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static RegistrationStatus fromDbValue(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
