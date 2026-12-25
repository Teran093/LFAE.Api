package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.LanguageDto;
import com.lfae.api.models.dto.LanguageUpdateRequest;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.repositories.LanguageTranslationRepository;
import com.lfae.api.utils.LanguageCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class LanguageService {

    private final LanguageRepository languageRepository;
    private final LanguageTranslationRepository translationRepository;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final ActivityLogRepository activityLogRepository;
    private final Clock clock;

    public LanguageService(LanguageRepository languageRepository,
                           LanguageTranslationRepository translationRepository,
                           DisplayLanguageResolver displayLanguageResolver,
                           ActivityLogRepository activityLogRepository,
                           Clock clock) {
        this.languageRepository = languageRepository;
        this.translationRepository = translationRepository;
        this.displayLanguageResolver = displayLanguageResolver;
        this.activityLogRepository = activityLogRepository;
        this.clock = clock;
    }

    public List<LanguageDto> findAll(String lang, boolean onlyActives) {
        return translationRepository.findAllByDisplayLanguage(
                displayLanguageResolver.resolve(lang), onlyActives);
    }

    /**
     * Turns a language on or off, or makes it the default; actorId is the owner doing it. Logs one
     * line when something changed, even if the previous default lost its flag too.
     */
    @Transactional
    public void update(UUID actorId, String code, LanguageUpdateRequest request) {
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

        boolean changed = language.isActive() != active || language.isDefault() != makeDefault;
        if (!changed) {
            return;
        }
        // Read before the default may move: the line names the language as the dashboard showed it
        String name = translationRepository.findName(language.getCode(), displayLanguageResolver.defaultCode())
                .orElse(language.getCode());

        boolean becomesDefault = makeDefault && !language.isDefault();

        // Only one default is allowed (unique index): unset the previous one first and flush.
        if (becomesDefault) {
            languageRepository.findDefault().ifPresent(previous -> previous.setDefault(false));
            languageRepository.flush();
        }

        language.setActive(active);
        language.setDefault(makeDefault);
        activityLogRepository.save(activityLine(actorId, language, name, becomesDefault));
    }

    // Becoming the default says more than being turned on, so it wins when both happen at once
    private ActivityLog activityLine(UUID actorId, Language saved, String name, boolean becameDefault) {
        if (becameDefault) {
            return ActivityLog.defaultLanguageChanged(actorId, saved.getCode(), name, clock.instant());
        }
        if (saved.isActive()) {
            return ActivityLog.languageActivated(actorId, saved.getCode(), name, clock.instant());
        }
        return ActivityLog.languageDeactivated(actorId, saved.getCode(), name, clock.instant());
    }
}
