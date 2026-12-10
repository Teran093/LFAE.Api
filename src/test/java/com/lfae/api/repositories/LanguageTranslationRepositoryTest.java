package com.lfae.api.repositories;

import com.lfae.api.models.dto.LanguageDto;
import com.lfae.api.models.entities.Language;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs against the local PostgreSQL (Flyway schema and seed data): the query and the
 * constraints use PostgreSQL features. Each test rolls back its changes.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LanguageTranslationRepositoryTest {

    @Autowired
    private LanguageRepository languageRepository;

    @Autowired
    private LanguageTranslationRepository translationRepository;

    @BeforeEach
    void setUp() {
        // The local data may have been changed from the dashboard: start from a known state
        languageRepository.findAll().forEach(language -> {
            language.setActive(language.getCode().equals("en") || language.getCode().equals("es"));
            language.setDefault(false);
        });
        languageRepository.flush();
        languageRepository.findById("en").orElseThrow().setDefault(true);
        languageRepository.flush();
    }

    @Test
    void returnsNamesInTheDisplayLanguageSortedByName() {
        List<LanguageDto> languages = translationRepository.findAllByDisplayLanguage("es", false);

        assertThat(languages).extracting(LanguageDto::name)
                .containsExactly("Alemán", "Español", "Francés", "Inglés", "Italiano", "Portugués");
    }

    @Test
    void findsOneNameInAnotherLanguage() {
        assertThat(translationRepository.findName("es", "en")).contains("Spanish");
        assertThat(translationRepository.findName("es", "de")).contains("Spanisch");
        assertThat(translationRepository.findName("es", "xx")).isEmpty();
    }

    @Test
    void onlyActivesFiltersInactiveLanguages() {
        List<LanguageDto> languages = translationRepository.findAllByDisplayLanguage("en", true);

        assertThat(languages).extracting(LanguageDto::code).containsExactly("en", "es");
        assertThat(languages).filteredOn(LanguageDto::isDefault)
                .extracting(LanguageDto::code).containsExactly("en");
    }

    @Test
    void fallsBackToTheCodeWhenATranslationIsMissing() {
        Language japanese = new Language();
        japanese.setCode("ja");
        languageRepository.saveAndFlush(japanese);

        List<LanguageDto> languages = translationRepository.findAllByDisplayLanguage("en", true);

        assertThat(languages).extracting(LanguageDto::name).contains("ja");
    }

    @Test
    void theDatabaseAllowsOnlyOneDefault() {
        languageRepository.findById("es").orElseThrow().setDefault(true);

        assertThatThrownBy(languageRepository::flush)
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
