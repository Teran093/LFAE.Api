package com.lfae.api.utils;

import java.text.Normalizer;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Builds the readable part of public URLs (/churches/torres-vedras) from a name, a city or a title.
 * The result always matches the database check: lowercase letters, digits and single hyphens.
 */
public final class Slugs {

    /** The longest slug the churches and events tables store. */
    public static final int MAX_LENGTH = 100;

    private Slugs() {
    }

    /**
     * "Gijón" -> "gijon", "CODE – Torres Vedras" -> "code-torres-vedras", "Düsseldorf" -> "dusseldorf".
     * Null when nothing usable is left (null, blank, or only symbols).
     */
    public static String fromText(String text) {
        if (text == null) {
            return null;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        String latin = replaceLettersWithoutAccents(lower);
        // "ó" becomes "o" + an accent mark; the second line drops the marks
        String decomposed = Normalizer.normalize(latin, Normalizer.Form.NFD);
        String withoutAccents = decomposed.replaceAll("\\p{M}", "");
        // Any run of other characters (spaces, dashes, dots, apostrophes) becomes one hyphen
        String hyphenated = withoutAccents.replaceAll("[^a-z0-9]+", "-");
        String slug = trimHyphens(hyphenated);
        if (slug.length() > MAX_LENGTH) {
            slug = trimHyphens(slug.substring(0, MAX_LENGTH));
        }
        if (slug.isEmpty()) {
            return null;
        }
        return slug;
    }

    /**
     * The first free slug among: the first text's, the second's, then the second's (or the first's) with a
     * number ("madrid-centro-2"). Null only if neither text gives a usable slug.
     *
     * @param isTaken whether a slug is already used (the trash included)
     */
    public static String suggest(String first, String second, Predicate<String> isTaken) {
        String fromFirst = fromText(first);
        if (fromFirst != null && !isTaken.test(fromFirst)) {
            return fromFirst;
        }
        String fromSecond = fromText(second);
        if (fromSecond != null && !isTaken.test(fromSecond)) {
            return fromSecond;
        }

        String base = fromSecond;
        if (base == null) {
            base = fromFirst;
        }
        if (base == null) {
            return null;
        }
        int number = 2;
        while (true) {
            String candidate = withNumber(base, number);
            if (!isTaken.test(candidate)) {
                return candidate;
            }
            number++;
        }
    }

    // "madrid" + 2 -> "madrid-2", shortening the base so the result still fits in MAX_LENGTH
    private static String withNumber(String base, int number) {
        String suffix = "-" + number;
        int room = MAX_LENGTH - suffix.length();
        String shortBase = base;
        if (shortBase.length() > room) {
            shortBase = trimHyphens(shortBase.substring(0, room));
        }
        return shortBase + suffix;
    }

    // Letters that NFD can't split into a base letter and an accent
    private static String replaceLettersWithoutAccents(String text) {
        return text.replace("ß", "ss")
                .replace("æ", "ae")
                .replace("œ", "oe")
                .replace("ø", "o")
                .replace("ł", "l")
                .replace("đ", "d");
    }

    private static String trimHyphens(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && text.charAt(start) == '-') {
            start++;
        }
        while (end > start && text.charAt(end - 1) == '-') {
            end--;
        }
        return text.substring(start, end);
    }
}
