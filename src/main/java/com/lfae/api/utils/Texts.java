package com.lfae.api.utils;

import java.util.ArrayList;
import java.util.List;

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

    /** A description's paragraphs: split at blank lines, never an empty paragraph; an empty list for null. */
    public static List<String> paragraphs(String text) {
        List<String> result = new ArrayList<>();
        if (text == null) {
            return result;
        }
        // \R is any line break (\n or \r\n); a "blank line" may hold spaces
        for (String paragraph : text.split("\\R\\s*\\R")) {
            String trimmed = paragraph.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }
}
