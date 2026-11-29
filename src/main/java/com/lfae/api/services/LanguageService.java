package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.LanguageDto;
import com.lfae.api.models.dto.LanguageUpdateRequest;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.repositories.LanguageTranslationRepository;
import com.lfae.api.utils.LanguageCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class LanguageService {

    private final LanguageRepository languageRepository;
    private final LanguageTranslationRepository translationRepository;
    private final DisplayLanguageResolver displayLanguageResolver;

    public LanguageService(LanguageRepository languageRepository,
                           LanguageTranslationRepository translationRepository,
                           DisplayLanguageResolver displayLanguageResolver) {
        this.languageRepository = languageRepository;
        this.translationRepository = translationRepository;
        this.displayLanguageResolver = displayLanguageResolver;
    }

    public List<LanguageDto> findAll(String lang, boolean onlyActives) {
        return translationRepository.findAllByDisplayLanguage(
                displayLanguageResolver.resolve(lang), onlyActives);
    }

    @Transactional
    public void update(String code, LanguageUpdateRequest request) {
        Language language = LanguageCodes.normalize(code)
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
}
