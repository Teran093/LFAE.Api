package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.LanguageUpdateRequest;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.repositories.LanguageTranslationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LanguageServiceTest {

    @Mock
    private LanguageRepository languageRepository;

    @Mock
    private LanguageTranslationRepository translationRepository;

    @InjectMocks
    private LanguageService service;

    private Language english;
    private Language spanish;

    @BeforeEach
    void setUp() {
        english = language("en", true, true);
        spanish = language("es", false, false);
        lenient().when(languageRepository.findById("en")).thenReturn(Optional.of(english));
        lenient().when(languageRepository.findById("es")).thenReturn(Optional.of(spanish));
        lenient().when(languageRepository.findDefault()).thenReturn(Optional.of(english));
    }

    @Nested
    class Update {

        @ParameterizedTest
        @ValueSource(strings = {"es", "ES", " es ", "es-ES"})
        void acceptsCodesWithCaseSpacesOrRegion(String code) {
            service.update(code, new LanguageUpdateRequest(true, false));

            assertThat(spanish.isActive()).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"english", "e", "xyz", "es_ES"})
        void rejectsInvalidCodesWithoutQueryingThem(String code) {
            assertThatThrownBy(() -> service.update(code, new LanguageUpdateRequest(true, false)))
                    .isInstanceOf(ResourceNotFoundException.class);
            verify(languageRepository, never()).findById(anyString());
        }

        @Test
        void rejectsUnknownLanguage() {
            when(languageRepository.findById("ja")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update("ja", new LanguageUpdateRequest(true, false)))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void rejectsInactiveDefault() {
            assertThatThrownBy(() -> service.update("es", new LanguageUpdateRequest(false, true)))
                    .isInstanceOf(BusinessValidationException.class)
                    .extracting("errorCode").isEqualTo("DEFAULT_LANGUAGE_MUST_BE_ACTIVE");
        }

        @Test
        void rejectsUnsettingTheCurrentDefault() {
            assertThatThrownBy(() -> service.update("en", new LanguageUpdateRequest(true, false)))
                    .isInstanceOf(BusinessValidationException.class)
                    .extracting("errorCode").isEqualTo("DEFAULT_LANGUAGE_REQUIRED");
            assertThat(english.isDefault()).isTrue();
        }

        @Test
        void movesTheDefaultAndFlushesBeforeSettingTheNewOne() {
            service.update("es", new LanguageUpdateRequest(true, true));

            assertThat(english.isDefault()).isFalse();
            assertThat(spanish.isDefault()).isTrue();
            assertThat(spanish.isActive()).isTrue();
            // The flush must reach the DB before the new default, or the unique index fails
            verify(languageRepository).flush();
        }

        @Test
        void keepsTheDefaultWhenUpdatingIt() {
            service.update("en", new LanguageUpdateRequest(true, true));

            assertThat(english.isDefault()).isTrue();
            verify(languageRepository, never()).flush();
        }
    }

    @Nested
    class FindAll {

        @Test
        void usesTheRequestedLanguageWhenActive() {
            spanish.setActive(true);
            when(translationRepository.findAllByDisplayLanguage("es", true)).thenReturn(List.of());

            service.findAll("es-ES", true);

            verify(translationRepository).findAllByDisplayLanguage("es", true);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "es", "english", "ja"})
        void fallsBackToTheDefaultLanguage(String lang) {
            // "es" is inactive in setUp, and "ja" doesn't exist
            lenient().when(languageRepository.findById("ja")).thenReturn(Optional.empty());

            service.findAll(lang, false);

            verify(translationRepository).findAllByDisplayLanguage("en", false);
        }

        @Test
        void failsWhenNoDefaultIsConfigured() {
            when(languageRepository.findDefault()).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.findAll(null, true))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    private static Language language(String code, boolean active, boolean isDefault) {
        Language language = new Language();
        language.setCode(code);
        language.setActive(active);
        language.setDefault(isDefault);
        return language;
    }
}
