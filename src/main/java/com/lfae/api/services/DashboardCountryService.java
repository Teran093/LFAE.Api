package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchReferenceResponse;
import com.lfae.api.models.dto.CountryTranslationResponse;
import com.lfae.api.models.dto.DashboardCountryResponse;
import com.lfae.api.models.dto.DashboardCountrySummaryResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.CountryTranslation;
import com.lfae.api.repositories.CountryRepository;
import com.lfae.api.repositories.CountryUsage;
import com.lfae.api.utils.Translations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The countries as the dashboard manages them: every name, and the churches in each. */
@Service
@Transactional(readOnly = true)
public class DashboardCountryService {

    private final CountryRepository countryRepository;
    private final DisplayLanguageResolver displayLanguageResolver;

    public DashboardCountryService(CountryRepository countryRepository,
                                   DisplayLanguageResolver displayLanguageResolver) {
        this.countryRepository = countryRepository;
        this.displayLanguageResolver = displayLanguageResolver;
    }

    /** Every country, sorted by its name in the dashboard's language (any existing one), with its church count. */
    public List<DashboardCountrySummaryResponse> findAll(String lang) {
        String language = displayLanguageResolver.resolveForDashboard(lang);
        String fallback = displayLanguageResolver.defaultCode();

        Map<String, Long> churchCounts = new HashMap<>();
        for (CountryUsage usage : countryRepository.countChurchesPerCountry()) {
            churchCounts.put(usage.countryCode(), usage.churchCount());
        }

        List<DashboardCountrySummaryResponse> result = new ArrayList<>();
        for (Country country : countryRepository.findAllWithTranslations()) {
            String name = Translations.pick(country.getTranslations(), language, fallback, CountryTranslation::getName);
            if (name == null) {
                name = country.getCode();
            }
            long churchCount = churchCounts.getOrDefault(country.getCode(), 0L);
            result.add(new DashboardCountrySummaryResponse(country.getCode(), name,
                    translationsOf(country, fallback), churchCount));
        }

        Collator collator = Collator.getInstance(Locale.forLanguageTag(language));
        result.sort(Comparator.comparing(DashboardCountrySummaryResponse::name, collator));
        return result;
    }

    /** One country with every name as stored, and the churches in it; the code is read in any case ("pt"). */
    public DashboardCountryResponse findByCode(String code) {
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        Country country = countryRepository.findById(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Country", normalized));
        String defaultLanguage = displayLanguageResolver.defaultCode();

        List<ChurchReferenceResponse> usedBy = new ArrayList<>();
        for (Church church : countryRepository.findChurchesIn(normalized)) {
            usedBy.add(new ChurchReferenceResponse(church.getId(), church.nameOrCity(defaultLanguage), church.getCity()));
        }
        Collator collator = Collator.getInstance(Locale.forLanguageTag(defaultLanguage));
        usedBy.sort(Comparator.comparing(ChurchReferenceResponse::name, collator));

        return new DashboardCountryResponse(country.getCode(), translationsOf(country, defaultLanguage), usedBy);
    }

    private static List<CountryTranslationResponse> translationsOf(Country country, String defaultLanguage) {
        List<CountryTranslationResponse> translations = new ArrayList<>();
        for (CountryTranslation translation : Translations.defaultFirst(country.getTranslations(), defaultLanguage)) {
            translations.add(new CountryTranslationResponse(translation.getLanguage().getCode(), translation.getName()));
        }
        return translations;
    }
}
