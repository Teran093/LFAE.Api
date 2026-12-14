package com.lfae.api.utils;

import com.lfae.api.models.entities.Translation;

import java.util.List;
import java.util.function.Function;

/** Picks a text from a resource's translations, falling back to another language when it's missing. */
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
