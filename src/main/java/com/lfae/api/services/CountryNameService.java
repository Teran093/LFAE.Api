package com.lfae.api.services;

import com.lfae.api.models.dto.CountryResponse;
import com.lfae.api.models.entities.CountryTranslation;
import com.lfae.api.repositories.CountryTranslationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The countries' names in one language, for answers that show many countries at once. */
@Service
@Transactional(readOnly = true)
public class CountryNameService {

    private final CountryTranslationRepository countryTranslationRepository;

    public CountryNameService(CountryTranslationRepository countryTranslationRepository) {
        this.countryTranslationRepository = countryTranslationRepository;
    }

    /**
     * Country code -> name in `language`, or in `fallback` where it has none ("PT" -> "Portugal").
     * One query for every country, so a list never asks once per row.
     */
    public Map<String, String> namesIn(String language, String fallback) {
        List<CountryTranslation> translations = countryTranslationRepository.findByLanguage_CodeIn(List.of(language, fallback));

        Map<String, String> names = new HashMap<>();
        for (CountryTranslation translation : translations) {
            String code = translation.getCountry().getCode();
            boolean inWantedLanguage = translation.getLanguage().getCode().equals(language);
            // The wanted language always wins; the fallback only fills a gap
            if (inWantedLanguage || !names.containsKey(code)) {
                names.put(code, translation.getName());
            }
        }
        return names;
    }

    /** The country for an answer, from the names namesIn returned; the code stands in for a missing name. */
    public static CountryResponse toResponse(String code, Map<String, String> names) {
        String name = names.get(code);
        if (name == null) {
            name = code;
        }
        return new CountryResponse(code, name);
    }
}
