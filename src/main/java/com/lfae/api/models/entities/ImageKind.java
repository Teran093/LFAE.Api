package com.lfae.api.models.entities;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/** Where a church's image is shown: its cover (at most one) or its gallery. Stored in lowercase. */
public enum ImageKind {
    COVER, GALLERY;

    // Also the JSON value, both ways: the API answers "cover" and accepts only lowercase values
    @JsonValue
    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ImageKind fromDbValue(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
