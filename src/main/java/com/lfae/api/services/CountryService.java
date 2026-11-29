package com.lfae.api.services;

import com.lfae.api.models.dto.CountryDto;
import com.lfae.api.repositories.CountryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class CountryService {

    private final CountryRepository countryRepository;
    private final DisplayLanguageResolver displayLanguageResolver;

    public CountryService(CountryRepository countryRepository, DisplayLanguageResolver displayLanguageResolver) {
        this.countryRepository = countryRepository;
        this.displayLanguageResolver = displayLanguageResolver;
    }

    public List<CountryDto> findAll(String lang) {
        return countryRepository.findAllByDisplayLanguage(displayLanguageResolver.resolve(lang));
    }
}
