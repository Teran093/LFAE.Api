package com.lfae.api.models.entities;

import java.util.Locale;

/** Why a Google login was refused. Only owners see it; the person is just told "no access". */
public enum LoginRejectionReason {
    NOT_REGISTERED, DEACTIVATED, EMAIL_UNVERIFIED, ACCOUNT_MISMATCH;

    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static LoginRejectionReason fromDbValue(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
