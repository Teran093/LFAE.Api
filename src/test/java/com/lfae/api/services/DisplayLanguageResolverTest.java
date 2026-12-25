package com.lfae.api.services;

import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.LanguageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DisplayLanguageResolverTest {

    @Mock
    private LanguageRepository languageRepository;

    @InjectMocks
    private DisplayLanguageResolver resolver;

    private Language spanish;

    @BeforeEach
    void setUp() {
        Language english = language("en", true, true);
        spanish = language("es", false, false);
        lenient().when(languageRepository.findById("en")).thenReturn(Optional.of(english));
        lenient().when(languageRepository.findById("es")).thenReturn(Optional.of(spanish));
        lenient().when(languageRepository.findById("ja")).thenReturn(Optional.empty());
        lenient().when(languageRepository.findDefault()).thenReturn(Optional.of(english));
    }

    @ParameterizedTest
    @ValueSource(strings = {"es", "ES", " es ", "es-ES"})
    void usesTheRequestedLanguageWhenActive(String lang) {
        spanish.setActive(true);

        assertThat(resolver.resolve(lang)).isEqualTo("es");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "es", "english", "ja"})
    void fallsBackToTheDefaultLanguage(String lang) {
        // "es" is inactive in setUp, and "ja" doesn't exist
        assertThat(resolver.resolve(lang)).isEqualTo("en");
    }

    @ParameterizedTest
    @ValueSource(strings = {"es", "ES", "es-ES"})
    void theDashboardAcceptsAnInactiveLanguage(String lang) {
        // "es" is inactive in setUp: the website would answer in English
        when(languageRepository.existsById("es")).thenReturn(true);

        assertThat(resolver.resolveForDashboard(lang)).isEqualTo("es");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "english", "ja"})
    void theDashboardFallsBackToTheDefaultForAnUnknownLanguage(String lang) {
        lenient().when(languageRepository.existsById("ja")).thenReturn(false);

        assertThat(resolver.resolveForDashboard(lang)).isEqualTo("en");
    }

    @Test
    void failsWhenNoDefaultIsConfigured() {
        when(languageRepository.findDefault()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resolver.resolve(null)).isInstanceOf(IllegalStateException.class);
    }

    private static Language language(String code, boolean active, boolean isDefault) {
        Language language = new Language();
        language.setCode(code);
        language.setActive(active);
        language.setDefault(isDefault);
        return language;
    }
}
