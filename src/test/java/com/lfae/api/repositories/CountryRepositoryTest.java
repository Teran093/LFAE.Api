package com.lfae.api.repositories;

import com.lfae.api.models.dto.CountryDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs against the local PostgreSQL (Flyway schema and seed data). */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CountryRepositoryTest {

    @Autowired
    private CountryRepository countryRepository;

    @Test
    void returnsNamesInTheDisplayLanguageSortedByName() {
        List<CountryDto> countries = countryRepository.findAllByDisplayLanguage("es");

        assertThat(countries).extracting(CountryDto::name)
                .startsWith("Alemania", "España", "Francia", "Italia", "Portugal", "Reino Unido");
    }

    @Test
    void fallsBackToTheCodeWhenATranslationIsMissing() {
        // The seed data has the US but no translations for it
        assertThat(countryRepository.findAllByDisplayLanguage("en"))
                .contains(new CountryDto("US", "US"));
    }
}
