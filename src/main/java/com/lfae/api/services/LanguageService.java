package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.LanguageDto;
import com.lfae.api.models.dto.LanguageUpdateRequest;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.repositories.LanguageTranslationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
@Transactional(readOnly = true)
public class LanguageService {

    /** ISO 639-1 code, optionally with a region: "es" or "es-es" (already lowercased). */
    private static final Pattern LANGUAGE_TAG = Pattern.compile("^[a-z]{2}(-[a-z]{2})?$");

    private final LanguageRepository languageRepository;
    private final LanguageTranslationRepository translationRepository;

    public LanguageService(LanguageRepository languageRepository,
                           LanguageTranslationRepository translationRepository) {
        this.languageRepository = languageRepository;
        this.translationRepository = translationRepository;
    }

    public List<LanguageDto> findAll(String lang, boolean onlyActives) {
        return translationRepository.findAllByDisplayLanguage(resolveDisplayLanguage(lang), onlyActives);
    }

    @Transactional
    public void update(String code, LanguageUpdateRequest request) {
        Language language = normalize(code)
                .flatMap(languageRepository::findById)
                .orElseThrow(() -> new ResourceNotFoundException("Language", code));

        boolean active = request.active();
        boolean makeDefault = request.isDefault();

        if (makeDefault && !active) {
            throw new BusinessValidationException(
                    "The default language must be active", "DEFAULT_LANGUAGE_MUST_BE_ACTIVE");
        }
        if (language.isDefault() && !makeDefault) {
            throw new BusinessValidationException(
                    "There must always be a default language. Mark another one as default instead.",
                    "DEFAULT_LANGUAGE_REQUIRED");
        }

        // Only one default is allowed (unique index): unset the previous one first and flush.
        if (makeDefault && !language.isDefault()) {
            languageRepository.findDefault().ifPresent(previous -> previous.setDefault(false));
            languageRepository.flush();
        }

        language.setActive(active);
        language.setDefault(makeDefault);
    }

    /** Uses the requested language if it exists and is active; otherwise the default one. */
    private String resolveDisplayLanguage(String lang) {
        return normalize(lang)
                .flatMap(languageRepository::findById)
                .filter(Language::isActive)
                .or(languageRepository::findDefault)
                .map(Language::getCode)
                .orElseThrow(() -> new IllegalStateException("No default language configured"));
    }

    /** "ES", " es " or "es-ES" -> "es"; anything else (e.g. "english") is not a language code. */
    private Optional<String> normalize(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String value = code.trim().toLowerCase(Locale.ROOT);
        return LANGUAGE_TAG.matcher(value).matches()
                ? Optional.of(value.substring(0, 2))
                : Optional.empty();
    }
}