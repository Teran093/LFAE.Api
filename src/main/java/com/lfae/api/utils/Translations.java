package com.lfae.api.utils;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.models.entities.Translation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Helpers for translated texts: picking a stored text, falling back to another language when it's
 * missing, and reading the texts a form sends.
 */
public final class Translations {

    private Translations() {
    }

    /**
     * The text in `lang`; if that translation is missing or leaves this text empty, the text in
     * `fallbackLang`; null if neither has it. Each text falls back on its own: a church can have
     * its city in Spanish and its name only in English.
     *
     * @param text which text to read, e.g. ChurchTranslation::getName
     */
    public static <T extends Translation> String pick(List<T> translations, String lang, String fallbackLang,
                                                      Function<T, String> text) {
        String wanted = in(translations, lang, text);
        if (wanted != null) {
            return wanted;
        }
        return in(translations, fallbackLang, text);
    }

    /**
     * A sorted copy for the dashboard's forms: the default language first, then the others by code,
     * so every form lists languages in the same order.
     */
    public static <T extends Translation> List<T> defaultFirst(List<T> translations, String defaultLang) {
        List<T> sorted = new ArrayList<>(translations);
        // "Is it NOT the default language?": false sorts before true, so the default comes first
        Comparator<T> defaultFirst = Comparator.comparing(translation -> !translation.getLanguage().getCode().equals(defaultLang));
        Comparator<T> byCode = Comparator.comparing(translation -> translation.getLanguage().getCode());
        sorted.sort(defaultFirst.thenComparing(byCode));
        return sorted;
    }

    /**
     * A form's texts by language code, in the order sent, without the languages it left empty. A
     * language sent twice is a 400 DUPLICATE_LANGUAGE.
     *
     * @param languageCode reads an entry's language, e.g. ChurchTranslationRequest::languageCode
     * @param isEmpty      true when the form left every text of that entry empty
     */
    public static <R> Map<String, R> sentByLanguage(List<R> sent, Function<R, String> languageCode,
                                                    Predicate<R> isEmpty) {
        Map<String, R> texts = new LinkedHashMap<>();
        for (R translation : sent) {
            if (isEmpty.test(translation)) {
                continue;
            }
            String code = languageCode.apply(translation);
            if (texts.containsKey(code)) {
                throw new BusinessValidationException(
                        "The language '" + code + "' is sent twice", "DUPLICATE_LANGUAGE");
            }
            texts.put(code, translation);
        }
        return texts;
    }

    /** The text in `lang` only, null if that translation is missing or leaves it empty. */
    public static <T extends Translation> String in(List<T> translations, String lang, Function<T, String> text) {
        for (T translation : translations) {
            if (translation.getLanguage().getCode().equals(lang)) {
                return text.apply(translation);
            }
        }
        return null;
    }
}
