package com.lfae.api.services;

import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.utils.LanguageCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Decides the language in which translated content is returned, the same way for every resource. */
@Service
@Transactional(readOnly = true)
public class DisplayLanguageResolver {

    private final LanguageRepository languageRepository;

    public DisplayLanguageResolver(LanguageRepository languageRepository) {
        this.languageRepository = languageRepository;
    }

    /** The requested language if it exists and is active; otherwise the default one. */
    public String resolve(String lang) {
        return LanguageCodes.normalize(lang)
                .flatMap(languageRepository::findById)
                .filter(Language::isActive)
                .map(Language::getCode)
                .orElseGet(this::defaultCode);
    }

    /**
     * For the dashboard: the requested language if it exists, active or not, so content can be
     * reviewed in a language before it goes live; otherwise the default one.
     */
    public String resolveForDashboard(String lang) {
        Optional<String> code = LanguageCodes.normalize(lang);
        if (code.isPresent() && languageRepository.existsById(code.get())) {
            return code.get();
        }
        return defaultCode();
    }

    /** The site's default language, used when content isn't translated into the requested one. */
    public String defaultCode() {
        return languageRepository.findDefault()
                .map(Language::getCode)
                .orElseThrow(() -> new IllegalStateException("No default language configured"));
    }
}
