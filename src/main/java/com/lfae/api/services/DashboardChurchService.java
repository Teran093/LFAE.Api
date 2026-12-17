package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchTranslationResponse;
import com.lfae.api.models.dto.DashboardChurchResponse;
import com.lfae.api.models.dto.DashboardChurchSummaryResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.utils.Translations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The churches as the dashboard manages them. The list comes in the dashboard's language; the form
 * gets every translation exactly as stored, with no fallback.
 */
@Service
@Transactional(readOnly = true)
public class DashboardChurchService {

    private final ChurchRepository churchRepository;
    private final CountryNameService countryNameService;
    private final DisplayLanguageResolver displayLanguageResolver;

    public DashboardChurchService(ChurchRepository churchRepository,
                                  CountryNameService countryNameService,
                                  DisplayLanguageResolver displayLanguageResolver) {
        this.churchRepository = churchRepository;
        this.countryNameService = countryNameService;
        this.displayLanguageResolver = displayLanguageResolver;
    }

    /**
     * Every church not in the trash, in the dashboard's language (any existing one, active or not),
     * sorted by country and then by city as the website does. The trash has its own list (part 7).
     */
    public List<DashboardChurchSummaryResponse> findAll(String lang) {
        String language = displayLanguageResolver.resolveForDashboard(lang);
        String fallback = displayLanguageResolver.defaultCode();
        Map<String, String> countryNames = countryNameService.namesIn(language, fallback);

        List<DashboardChurchSummaryResponse> result = new ArrayList<>();
        for (Church church : churchRepository.findByDeletedAtIsNull()) {
            String name = Translations.pick(church.getTranslations(), language, fallback, ChurchTranslation::getName);
            String countryCode = church.getCountry().getCode();
            result.add(new DashboardChurchSummaryResponse(
                    church.getId(),
                    church.getSlug(),
                    church.getType(),
                    name,
                    church.getCity(),
                    localizedCity(church, language),
                    CountryNameService.toResponse(countryCode, countryNames),
                    church.getUpdatedAt()));
        }

        // A Collator sorts "Ávila" next to "Avilés", not after "Zaragoza"
        Collator collator = Collator.getInstance(Locale.forLanguageTag(language));
        Comparator<DashboardChurchSummaryResponse> byCountry = Comparator.comparing(c -> c.country().name(), collator);
        Comparator<DashboardChurchSummaryResponse> byCity = Comparator.comparing(DashboardChurchSummaryResponse::city, collator);
        result.sort(byCountry.thenComparing(byCity));
        return result;
    }

    /** One church for the form. A church in the trash is not found here: part 7 shows the trash. */
    public DashboardChurchResponse findById(UUID id) {
        Church church = churchRepository.findById(id)
                .filter(found -> !found.isInTrash())
                .orElseThrow(() -> new ResourceNotFoundException("Church", id.toString()));

        return new DashboardChurchResponse(
                church.getId(),
                church.getType(),
                church.getSlug(),
                church.getCountry().getCode(),
                church.getCity(),
                church.getAddress(),
                church.getLatitude(),
                church.getLongitude(),
                translations(church),
                church.getCreatedAt(),
                church.getUpdatedAt());
    }

    // Only when it adds something: no translation in `language`, or the same as the local name, gives null
    private static String localizedCity(Church church, String language) {
        String translated = Translations.in(church.getTranslations(), language, ChurchTranslation::getCity);
        if (translated == null) {
            return null;
        }
        if (translated.equals(church.getCity())) {
            return null;
        }
        return translated;
    }

    // As stored, no fallback; the default language first, then the others by code, so the form keeps its order
    private List<ChurchTranslationResponse> translations(Church church) {
        String defaultLanguage = displayLanguageResolver.defaultCode();

        List<ChurchTranslation> sorted = new ArrayList<>(church.getTranslations());
        // "Is it NOT the default language?": false sorts before true, so the default comes first
        Comparator<ChurchTranslation> defaultFirst =
                Comparator.comparing(translation -> !translation.getLanguage().getCode().equals(defaultLanguage));
        Comparator<ChurchTranslation> byCode = Comparator.comparing(translation -> translation.getLanguage().getCode());
        sorted.sort(defaultFirst.thenComparing(byCode));

        List<ChurchTranslationResponse> result = new ArrayList<>();
        for (ChurchTranslation translation : sorted) {
            result.add(new ChurchTranslationResponse(
                    translation.getLanguage().getCode(),
                    translation.getName(),
                    translation.getCity(),
                    translation.getDescription()));
        }
        return result;
    }
}
