package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchReferenceResponse;
import com.lfae.api.models.dto.CountryNamesRequest;
import com.lfae.api.models.dto.CountryRequest;
import com.lfae.api.models.dto.CountryTranslationRequest;
import com.lfae.api.models.dto.CountryTranslationResponse;
import com.lfae.api.models.dto.DashboardCountryResponse;
import com.lfae.api.models.dto.DashboardCountrySummaryResponse;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.CountryTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.CountryRepository;
import com.lfae.api.repositories.CountryTranslationRepository;
import com.lfae.api.repositories.CountryUsage;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.utils.Languages;
import com.lfae.api.utils.Translations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * The countries as the dashboard manages them: every name, and the churches in each. Every signed-in
 * user reads them; only owners add, rename and delete them (SecurityConfig decides who calls what).
 */
@Service
@Transactional(readOnly = true)
public class DashboardCountryService {

    // Every code ISO 3166-1 assigns, as Java knows them ("BE", "PT"…): the only ones that can be added
    private static final Set<String> ISO_CODES = Locale.getISOCountries(Locale.IsoCountryCode.PART1_ALPHA2);

    private final CountryRepository countryRepository;
    private final CountryTranslationRepository countryTranslationRepository;
    private final LanguageRepository languageRepository;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final ActivityLogRepository activityLogRepository;
    private final Clock clock;

    public DashboardCountryService(CountryRepository countryRepository,
                                   CountryTranslationRepository countryTranslationRepository,
                                   LanguageRepository languageRepository,
                                   DisplayLanguageResolver displayLanguageResolver,
                                   ActivityLogRepository activityLogRepository,
                                   Clock clock) {
        this.countryRepository = countryRepository;
        this.countryTranslationRepository = countryTranslationRepository;
        this.languageRepository = languageRepository;
        this.displayLanguageResolver = displayLanguageResolver;
        this.activityLogRepository = activityLogRepository;
        this.clock = clock;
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

    /**
     * The ISO codes not added yet, sorted, for the "Add country" select. The browser names them: the
     * native image only knows the default locale's country names.
     */
    public List<String> findAvailableCodes() {
        Set<String> available = new TreeSet<>(ISO_CODES);
        for (Country country : countryRepository.findAll()) {
            available.remove(country.getCode());
        }
        return new ArrayList<>(available);
    }

    /** One country with every name as stored, and the churches in it; the code is read in any case ("pt"). */
    public DashboardCountryResponse findByCode(String code) {
        return toResponse(findCountry(code));
    }

    /** Adds a country, usable at once in every church's form. Every check runs before the first change. */
    @Transactional
    public DashboardCountryResponse create(UUID actorId, CountryRequest request) {
        String code = request.code();
        if (!ISO_CODES.contains(code)) {
            throw new BusinessValidationException("'" + code + "' is not an ISO 3166-1 country code", "UNKNOWN_COUNTRY_CODE");
        }
        if (countryRepository.existsById(code)) {
            throw new ConflictException("The country '" + code + "' is already added", "COUNTRY_EXISTS");
        }
        Map<String, String> names = namesByLanguage(request.translations());
        String name = requireDefaultName(names);
        Map<String, Language> languages = Languages.findEach(languageRepository, names.keySet());
        requireFreeNames(names, code);

        Country country = new Country(code);
        applyNames(country, names, languages);
        countryRepository.save(country);

        activityLogRepository.save(ActivityLog.countryCreated(actorId, code, name, clock.instant()));
        return toResponse(country);
    }

    /**
     * Saves every name: a language left empty is deleted. Saving without changes logs nothing. The
     * website and every church show the new names at once.
     */
    @Transactional
    public DashboardCountryResponse update(UUID actorId, String code, CountryNamesRequest request) {
        Country country = findCountry(code);

        Map<String, String> names = namesByLanguage(request.translations());
        String name = requireDefaultName(names);
        Map<String, Language> languages = Languages.findEach(languageRepository, names.keySet());
        requireFreeNames(names, country.getCode());

        if (hasSameNames(country, names)) {
            return toResponse(country);
        }
        applyNames(country, names, languages);

        activityLogRepository.save(ActivityLog.countryUpdated(actorId, country.getCode(), name, clock.instant()));
        return toResponse(country);
    }

    /**
     * Deletes a country no church or event uses, with its names. One in use, by the trash too, is a 409:
     * the dashboard lists its churches from findByCode, so they can be moved or deleted first.
     */
    @Transactional
    public void delete(UUID actorId, String code) {
        Country country = findCountry(code);
        long churchCount = countryRepository.countChurchesIn(country.getCode());
        if (churchCount > 0) {
            throw new ConflictException(
                    "The country '" + country.getCode() + "' has " + churchCount + " church(es), the trash included",
                    "COUNTRY_IN_USE");
        }
        long eventCount = countryRepository.countEventsIn(country.getCode());
        if (eventCount > 0) {
            throw new ConflictException(
                    "The country '" + country.getCode() + "' has " + eventCount + " event(s), the trash included",
                    "COUNTRY_IN_USE");
        }
        String name = nameForLog(country);
        countryRepository.delete(country);
        activityLogRepository.save(ActivityLog.countryDeleted(actorId, country.getCode(), name, clock.instant()));
    }

    // A country saved before the default language changed may lack it, and the log needs a name: any
    // other then, or the code as a last resort (never a reason to block the delete)
    private String nameForLog(Country country) {
        String name = Translations.in(country.getTranslations(), displayLanguageResolver.defaultCode(),
                CountryTranslation::getName);
        if (name != null) {
            return name;
        }
        if (!country.getTranslations().isEmpty()) {
            return country.getTranslations().getFirst().getName();
        }
        return country.getCode();
    }

    private Country findCountry(String code) {
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        return countryRepository.findById(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Country", normalized));
    }

    private DashboardCountryResponse toResponse(Country country) {
        String defaultLanguage = displayLanguageResolver.defaultCode();

        List<ChurchReferenceResponse> usedBy = new ArrayList<>();
        for (Church church : countryRepository.findChurchesIn(country.getCode())) {
            usedBy.add(new ChurchReferenceResponse(church.getId(), church.nameOrCity(defaultLanguage), church.getCity()));
        }
        Collator collator = Collator.getInstance(Locale.forLanguageTag(defaultLanguage));
        usedBy.sort(Comparator.comparing(ChurchReferenceResponse::name, collator));

        return new DashboardCountryResponse(country.getCode(), translationsOf(country, defaultLanguage), usedBy);
    }

    // Language code -> name, without the languages the form left empty
    private static Map<String, String> namesByLanguage(List<CountryTranslationRequest> sent) {
        Map<String, CountryTranslationRequest> byLanguage = Translations.sentByLanguage(sent,
                CountryTranslationRequest::languageCode, translation -> translation.name() == null);
        Map<String, String> names = new LinkedHashMap<>();
        for (Map.Entry<String, CountryTranslationRequest> entry : byLanguage.entrySet()) {
            names.put(entry.getKey(), entry.getValue().name());
        }
        return names;
    }

    private static boolean hasSameNames(Country country, Map<String, String> names) {
        if (country.getTranslations().size() != names.size()) {
            return false;
        }
        for (CountryTranslation stored : country.getTranslations()) {
            String sent = names.get(stored.getLanguage().getCode());
            if (!stored.getName().equals(sent)) {
                return false;
            }
        }
        return true;
    }

    // Edits the existing rows instead of replacing them all: Hibernate inserts before it deletes, so a
    // new "en" row would clash with the old one (one row per country and language)
    private static void applyNames(Country country, Map<String, String> names, Map<String, Language> languages) {
        country.getTranslations().removeIf(stored -> !names.containsKey(stored.getLanguage().getCode()));

        for (Map.Entry<String, String> entry : names.entrySet()) {
            CountryTranslation stored = findTranslation(country, entry.getKey());
            if (stored == null) {
                country.getTranslations().add(new CountryTranslation(country, languages.get(entry.getKey()), entry.getValue()));
            } else {
                stored.setName(entry.getValue());
            }
        }
    }

    private static CountryTranslation findTranslation(Country country, String languageCode) {
        for (CountryTranslation translation : country.getTranslations()) {
            if (translation.getLanguage().getCode().equals(languageCode)) {
                return translation;
            }
        }
        return null;
    }

    // The name every other language falls back to, also used in the activity log
    private String requireDefaultName(Map<String, String> names) {
        String defaultLanguage = displayLanguageResolver.defaultCode();
        String name = names.get(defaultLanguage);
        if (name == null) {
            throw new BusinessValidationException(
                    "The country needs a name in the default language ('" + defaultLanguage + "')",
                    "COUNTRY_NAME_REQUIRED");
        }
        return name;
    }

    // No other country may have the same name in the same language: a list would show one name for two
    // countries. The same name in two languages is fine ("Portugal"). ownCode is the country being saved
    private void requireFreeNames(Map<String, String> names, String ownCode) {
        for (Map.Entry<String, String> entry : names.entrySet()) {
            for (String otherCode : countryTranslationRepository.findCodesByName(entry.getKey(), entry.getValue())) {
                if (!otherCode.equals(ownCode)) {
                    throw new ConflictException(
                            "Another country is already called '" + entry.getValue() + "'", "COUNTRY_NAME_TAKEN");
                }
            }
        }
    }

    private static List<CountryTranslationResponse> translationsOf(Country country, String defaultLanguage) {
        List<CountryTranslationResponse> translations = new ArrayList<>();
        for (CountryTranslation translation : Translations.defaultFirst(country.getTranslations(), defaultLanguage)) {
            translations.add(new CountryTranslationResponse(translation.getLanguage().getCode(), translation.getName()));
        }
        return translations;
    }
}
