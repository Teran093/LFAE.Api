package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.LanguageUpdateRequest;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.repositories.LanguageTranslationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LanguageServiceTest {

    @Mock
    private LanguageRepository languageRepository;

    @Mock
    private LanguageTranslationRepository translationRepository;

    @Mock
    private DisplayLanguageResolver displayLanguageResolver;

    @Mock
    private ActivityLogRepository activityLogRepository;

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final UUID OWNER = UUID.randomUUID();

    private LanguageService service;

    private Language english;
    private Language spanish;

    @BeforeEach
    void setUp() {
        service = new LanguageService(languageRepository, translationRepository, displayLanguageResolver,
                activityLogRepository, Clock.fixed(NOW, ZoneOffset.UTC));
        english = language("en", true, true);
        spanish = language("es", false, false);
        lenient().when(languageRepository.findById("en")).thenReturn(Optional.of(english));
        lenient().when(languageRepository.findById("es")).thenReturn(Optional.of(spanish));
        lenient().when(languageRepository.findDefault()).thenReturn(Optional.of(english));
        lenient().when(displayLanguageResolver.defaultCode()).thenReturn("en");
        lenient().when(translationRepository.findName("es", "en")).thenReturn(Optional.of("Spanish"));
    }

    @Nested
    class Update {

        @ParameterizedTest
        @ValueSource(strings = {"es", "ES", " es ", "es-ES"})
        void acceptsCodesWithCaseSpacesOrRegion(String code) {
            service.update(OWNER, code, new LanguageUpdateRequest(true, false));

            assertThat(spanish.isActive()).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"english", "e", "xyz", "es_ES"})
        void rejectsInvalidCodesWithoutQueryingThem(String code) {
            assertThatThrownBy(() -> service.update(OWNER, code, new LanguageUpdateRequest(true, false)))
                    .isInstanceOf(ResourceNotFoundException.class);
            verify(languageRepository, never()).findById(anyString());
        }

        @Test
        void rejectsUnknownLanguage() {
            when(languageRepository.findById("ja")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(OWNER, "ja", new LanguageUpdateRequest(true, false)))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void rejectsInactiveDefault() {
            assertThatThrownBy(() -> service.update(OWNER, "es", new LanguageUpdateRequest(false, true)))
                    .isInstanceOf(BusinessValidationException.class)
                    .extracting("errorCode").isEqualTo("DEFAULT_LANGUAGE_MUST_BE_ACTIVE");
        }

        @Test
        void rejectsUnsettingTheCurrentDefault() {
            assertThatThrownBy(() -> service.update(OWNER, "en", new LanguageUpdateRequest(true, false)))
                    .isInstanceOf(BusinessValidationException.class)
                    .extracting("errorCode").isEqualTo("DEFAULT_LANGUAGE_REQUIRED");
            assertThat(english.isDefault()).isTrue();
        }

        @Test
        void movesTheDefaultAndFlushesBeforeSettingTheNewOne() {
            service.update(OWNER, "es", new LanguageUpdateRequest(true, true));

            assertThat(english.isDefault()).isFalse();
            assertThat(spanish.isDefault()).isTrue();
            assertThat(spanish.isActive()).isTrue();
            // The flush must reach the DB before the new default, or the unique index fails
            verify(languageRepository).flush();
        }

        @Test
        void keepsTheDefaultWhenUpdatingIt() {
            service.update(OWNER, "en", new LanguageUpdateRequest(true, true));

            assertThat(english.isDefault()).isTrue();
            verify(languageRepository, never()).flush();
        }

        @Test
        void logsOneLineNamedInTheDefaultLanguage() {
            service.update(OWNER, "es", new LanguageUpdateRequest(true, true));

            ArgumentCaptor<ActivityLog> line = ArgumentCaptor.forClass(ActivityLog.class);
            verify(activityLogRepository).save(line.capture());
            assertThat(line.getValue().getUserId()).isEqualTo(OWNER);
            // One line, even though Spanish was also turned on and English stopped being the default
            assertThat(line.getValue().getAction()).isEqualTo(ActivityAction.DEFAULT_CHANGE);
            assertThat(line.getValue().getTargetType()).isEqualTo("language");
            assertThat(line.getValue().getTargetId()).isEqualTo("es");
            // Named in English, the default before this change made Spanish the default
            assertThat(line.getValue().getTargetName()).isEqualTo("Spanish");
            assertThat(line.getValue().getOccurredAt()).isEqualTo(NOW);
        }

        @Test
        void logsTurningALanguageOnAndOff() {
            service.update(OWNER, "es", new LanguageUpdateRequest(true, false));
            service.update(OWNER, "es", new LanguageUpdateRequest(false, false));

            ArgumentCaptor<ActivityLog> lines = ArgumentCaptor.forClass(ActivityLog.class);
            verify(activityLogRepository, times(2)).save(lines.capture());
            assertThat(lines.getAllValues()).extracting(ActivityLog::getAction)
                    .containsExactly(ActivityAction.ACTIVATE, ActivityAction.DEACTIVATE);
        }

        @Test
        void anUntranslatedLanguageIsNamedByItsCode() {
            when(translationRepository.findName("es", "en")).thenReturn(Optional.empty());

            service.update(OWNER, "es", new LanguageUpdateRequest(true, false));

            ArgumentCaptor<ActivityLog> line = ArgumentCaptor.forClass(ActivityLog.class);
            verify(activityLogRepository).save(line.capture());
            assertThat(line.getValue().getTargetName()).isEqualTo("es");
        }

        @Test
        void sendingTheSameValuesLogsNothing() {
            service.update(OWNER, "es", new LanguageUpdateRequest(false, false));

            verify(activityLogRepository, never()).save(any());
        }

        @Test
        void aRefusedChangeLogsNothing() {
            assertThatThrownBy(() -> service.update(OWNER, "es", new LanguageUpdateRequest(false, true)))
                    .isInstanceOf(BusinessValidationException.class);

            verify(activityLogRepository, never()).save(any());
        }
    }

    @Test
    void findAllQueriesInTheResolvedLanguage() {
        when(displayLanguageResolver.resolve("ja")).thenReturn("en");
        when(translationRepository.findAllByDisplayLanguage("en", true)).thenReturn(List.of());

        service.findAll("ja", true);

        verify(translationRepository).findAllByDisplayLanguage("en", true);
    }

    private static Language language(String code, boolean active, boolean isDefault) {
        Language language = new Language();
        language.setCode(code);
        language.setActive(active);
        language.setDefault(isDefault);
        return language;
    }
}
