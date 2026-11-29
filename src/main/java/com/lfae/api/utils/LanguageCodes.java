package com.lfae.api.utils;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Parses the language codes that clients send (path variables, ?lang=, Accept-Language-like tags). */
public final class LanguageCodes {

    /** ISO 639-1 code, optionally with a region: "es" or "es-es" (already lowercased). */
    private static final Pattern LANGUAGE_TAG = Pattern.compile("^[a-z]{2}(-[a-z]{2})?$");

    private LanguageCodes() {
    }

    /** "ES", " es " or "es-ES" -> "es"; anything else (e.g. "english") is not a language code. */
    public static Optional<String> normalize(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String value = code.trim().toLowerCase(Locale.ROOT);
        return LANGUAGE_TAG.matcher(value).matches()
                ? Optional.of(value.substring(0, 2))
                : Optional.empty();
    }
}
