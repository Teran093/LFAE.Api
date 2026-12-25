package com.lfae.api.utils;

/** Small helpers for the texts that forms send. */
public final class Texts {

    private Texts() {
    }

    /** The text without spaces at either end, or null when nothing is left: the tables store NULL, never "". */
    public static String trimToNull(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed;
    }
}
