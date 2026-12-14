package com.lfae.api.models.entities;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/** Whether a place is a church or a mission centre. Stored in lowercase ('mission_center'). */
public enum ChurchType {
    CHURCH, MISSION_CENTER;

    // Also the JSON value, both ways: the API answers "mission_center" and accepts only lowercase
    @JsonValue
    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ChurchType fromDbValue(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
