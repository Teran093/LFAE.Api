package com.lfae.api.models.entities;

import java.util.Locale;

/** What a dashboard user can do. Stored in lowercase ('owner'), as the users table requires. */
public enum Role {
    OWNER, EDITOR, CONTRIBUTOR;

    public String dbValue(){
        return name().toLowerCase(Locale.ROOT);
    }

    public static Role fromDbValue(String value){
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
