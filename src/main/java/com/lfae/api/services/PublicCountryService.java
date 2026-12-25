package com.lfae.api.services;

import com.lfae.api.models.dto.CountryResponse;
import com.lfae.api.models.entities.Country;
import com.lfae.api.repositories.CountryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The countries as the website and the church form show them: code and name in one language. */
@Service
@Transactional(readOnly = true)
public class PublicCountryService {

    private final CountryRepository countryRepository;
    private final CountryNameService countryNameService;
    private final DisplayLanguageResolver displayLanguageResolver;

    public PublicCountryService(CountryRepository countryRepository,
                                CountryNameService countryNameService,
                                DisplayLanguageResolver displayLanguageResolver) {
        this.countryRepository = countryRepository;
        this.countryNameService = countryNameService;
        this.displayLanguageResolver = displayLanguageResolver;
    }

    /**
     * Every country, sorted by its name in `lang`; a missing name falls back to the default
     * language. An unknown or inactive `lang` reads as the default language.
     */
    public List<CountryResponse> findAll(String lang) {
        String language = displayLanguageResolver.resolve(lang);
        Map<String, String> names = countryNameService.namesIn(language, displayLanguageResolver.defaultCode());

        List<CountryResponse> result = new ArrayList<>();
        for (Country country : countryRepository.findAll()) {
            result.add(CountryNameService.toResponse(country.getCode(), names));
        }

        // Sorts as a reader of that language expects: "Österreich" among the O's, not after "Z"
        Collator collator = Collator.getInstance(Locale.forLanguageTag(language));
        result.sort(Comparator.comparing(CountryResponse::name, collator));
        return result;
    }
}
