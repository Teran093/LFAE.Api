package com.lfae.api.utils;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.LanguageRepository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/** Looks up the languages a form writes texts in. */
public final class Languages {

    private Languages() {
    }

    /**
     * Each code's language, in the same order; an unknown code is a 400 UNKNOWN_LANGUAGE. Inactive
     * languages are fine: texts can be written before a language goes live.
     */
    public static Map<String, Language> findEach(LanguageRepository languageRepository, Collection<String> codes) {
        Map<String, Language> languages = new LinkedHashMap<>();
        for (String code : codes) {
            Language language = languageRepository.findById(code)
                    .orElseThrow(() -> new BusinessValidationException(
                            "Unknown language: '" + code + "'", "UNKNOWN_LANGUAGE"));
            languages.put(code, language);
        }
        return languages;
    }
}
