package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.EventAdminDto;
import com.lfae.api.models.dto.EventAdminRequest;
import com.lfae.api.models.dto.EventAdminSummaryDto;
import com.lfae.api.models.dto.EventTranslationRequest;
import com.lfae.api.models.entities.Event;
import com.lfae.api.repositories.LanguageRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs against the local PostgreSQL: replacing translations depends on the real unique
 * constraint and on Hibernate's flush order. Each test rolls back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({EventAdminService.class, DisplayLanguageResolver.class})
class EventAdminServiceTest {

    private static final LocalDateTime START = LocalDateTime.parse("2027-07-10T20:00");

    @Autowired
    private EventAdminService service;

    @Autowired
    private LanguageRepository languageRepository;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void setUp() {
        // Known state: English is the default, Spanish is also active, the rest are inactive
        languageRepository.findAll().forEach(language -> {
            language.setActive(language.getCode().equals("en") || language.getCode().equals("es"));
            language.setDefault(false);
        });
        languageRepository.flush();
        languageRepository.findById("en").orElseThrow().setDefault(true);
        languageRepository.flush();
    }

    @Test
    void createsAnEventStoringTheWallClockTimeInUtc() {
        EventAdminDto created = service.create(request(Map.of("en", texts("Conference"))));

        Event stored = entityManager.find(Event.class, created.id());
        // 20:00 in Madrid in July (CEST, +02:00)
        assertThat(stored.getStartDate()).isEqualTo(Instant.parse("2027-07-10T18:00:00Z"));
        assertThat(created.startDate()).isEqualTo(START);
        assertThat(created.creationDate()).isNotNull();
        assertThat(created.countryCode()).isEqualTo("ES");
        assertThat(created.missingLanguages()).containsExactly("es");
    }

    @Test
    void requiresTheDefaultLanguageTranslation() {
        assertThatThrownBy(() -> service.create(request(Map.of("es", texts("Conferencia")))))
                .isInstanceOf(BusinessValidationException.class)
                .extracting("errorCode").isEqualTo("EVENT_DEFAULT_TRANSLATION_REQUIRED");
    }

    @Test
    void rejectsAnEndBeforeTheStart() {
        EventAdminRequest request = new EventAdminRequest(START, START.minusHours(1), "Europe/Madrid",
                true, null, null, null, Map.of("en", texts("Conference")));

        assertThatThrownBy(() -> service.create(request))
                .extracting("errorCode").isEqualTo("EVENT_INVALID_DATES");
    }

    @ParameterizedTest
    @ValueSource(strings = {"+02:00", "Mars/Base", "CEST"})
    void rejectsTimeZonesThatAreNotIanaRegions(String timeZone) {
        EventAdminRequest request = new EventAdminRequest(START, null, timeZone,
                true, null, null, null, Map.of("en", texts("Conference")));

        assertThatThrownBy(() -> service.create(request))
                .extracting("errorCode").isEqualTo("EVENT_INVALID_TIME_ZONE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"xx", "EN", "en-GB"})
    void rejectsUnknownLanguageCodes(String code) {
        EventAdminRequest request = request(Map.of("en", texts("Conference"), code, texts("Other")));

        assertThatThrownBy(() -> service.create(request))
                .extracting("errorCode").isEqualTo("UNKNOWN_LANGUAGE");
    }

    @Test
    void rejectsAnUnknownCountry() {
        EventAdminRequest request = new EventAdminRequest(START, null, "Europe/Madrid",
                true, "ZZ", null, null, Map.of("en", texts("Conference")));

        assertThatThrownBy(() -> service.create(request))
                .extracting("errorCode").isEqualTo("UNKNOWN_COUNTRY");
    }

    @Test
    void updateReplacesTheTranslations() {
        UUID id = service.create(request(Map.of("en", texts("Conference"), "es", texts("Conferencia")))).id();

        // en changes, es is removed, pt (inactive, being prepared) is added
        EventAdminDto updated = service.update(id, request(Map.of(
                "en", new EventTranslationRequest("European conference", "  "),
                "pt", texts("Conferência"))));
        entityManager.clear();

        assertThat(updated.translations()).containsOnlyKeys("en", "pt");
        assertThat(updated.translations().get("en").description()).isNull();
        assertThat(service.findById(id).translations().get("en").name()).isEqualTo("European conference");
        assertThat(updated.missingLanguages()).containsExactly("es");
    }

    @Test
    void updateCanRemoveAndAddBackTheSameLanguage() {
        UUID id = service.create(request(Map.of("en", texts("Conference"), "es", texts("Conferencia")))).id();
        service.update(id, request(Map.of("en", texts("Conference"))));
        service.update(id, request(Map.of("en", texts("Conference"), "es", texts("Conferencia europea"))));
        entityManager.clear();

        assertThat(service.findById(id).translations().get("es").name()).isEqualTo("Conferencia europea");
    }

    @Test
    void deleteRemovesTheEventAndItsTranslations() {
        UUID id = service.create(request(Map.of("en", texts("Conference")))).id();

        service.delete(id);
        entityManager.flush();

        assertThatThrownBy(() -> service.findById(id)).isInstanceOf(ResourceNotFoundException.class);
        Long translations = entityManager.createQuery(
                        "select count(t) from EventTranslation t where t.event.id = :id", Long.class)
                .setParameter("id", id).getSingleResult();
        assertThat(translations).isZero();
    }

    @Test
    void listsEveryEventNewestFirstWithItsDefaultName() {
        UUID older = service.create(request(Map.of("en", texts("Older")))).id();
        UUID newer = service.create(new EventAdminRequest(START.plusYears(1), null, "Europe/Lisbon",
                false, null, null, null, Map.of("en", texts("Newer"), "es", texts("Más nuevo")))).id();
        entityManager.clear();

        // Filter out events that may already exist in the local database
        List<EventAdminSummaryDto> events = service.findAll().stream()
                .filter(e -> e.id().equals(older) || e.id().equals(newer))
                .toList();

        assertThat(events).extracting(EventAdminSummaryDto::name).containsExactly("Newer", "Older");
        assertThat(events.getFirst().active()).isFalse();
        assertThat(events.getFirst().languages()).containsExactly("en", "es");
        assertThat(events.getFirst().missingLanguages()).isEmpty();
        assertThat(events.get(1).missingLanguages()).containsExactly("es");
    }

    private static EventAdminRequest request(Map<String, EventTranslationRequest> translations) {
        return new EventAdminRequest(START, null, "Europe/Madrid", true, "es", "Madrid", null, translations);
    }

    private static EventTranslationRequest texts(String name) {
        return new EventTranslationRequest(name, null);
    }
}
