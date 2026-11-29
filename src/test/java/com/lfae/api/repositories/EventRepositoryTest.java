package com.lfae.api.repositories;

import com.lfae.api.models.dto.TranslatedEventRow;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventTranslation;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs against the local PostgreSQL (Flyway schema and seed data). Each test rolls back. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EventRepositoryTest {

    private static final Instant NOW = Instant.parse("2027-03-01T12:00:00Z");

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private LanguageRepository languageRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void returnsTheRequestedTranslationAndCountryName() {
        Event event = event(NOW.plus(Duration.ofDays(10)), true, "ES");
        translate(event, "en", "European conference", "In English");
        translate(event, "es", "Conferencia europea", "En español");

        TranslatedEventRow row = upcoming("es", "en").getFirst();

        assertThat(row.contentLanguage()).isEqualTo("es");
        assertThat(row.name()).isEqualTo("Conferencia europea");
        assertThat(row.description()).isEqualTo("En español");
        assertThat(row.countryName()).isEqualTo("España");
    }

    @Test
    void fallsBackToTheDefaultTranslationWithoutMixingLanguages() {
        Event event = event(NOW.plus(Duration.ofDays(10)), true, "PT");
        translate(event, "en", "Youth camp", "In English");
        // A Portuguese translation without description must not borrow the English one
        translate(event, "pt", "Acampamento", null);
        Event onlyEnglish = event(NOW.plus(Duration.ofDays(20)), true, null);
        translate(onlyEnglish, "en", "Prayer night", "In English");

        List<TranslatedEventRow> rows = upcoming("pt", "en");

        assertThat(rows).extracting(TranslatedEventRow::name).containsExactly("Acampamento", "Prayer night");
        assertThat(rows.getFirst().description()).isNull();
        assertThat(rows.get(1).contentLanguage()).isEqualTo("en");
        assertThat(rows.get(1).countryName()).isNull();
    }

    @Test
    void leavesOutEventsWithoutRequestedOrDefaultTranslation() {
        Event event = event(NOW.plus(Duration.ofDays(10)), true, null);
        translate(event, "de", "Nur Deutsch", null);

        assertThat(upcoming("es", "en")).isEmpty();
    }

    @Test
    void listsOnlyActiveEventsThatHaveNotEndedSoonestFirst() {
        Event later = event(NOW.plus(Duration.ofDays(30)), true, null);
        Event sooner = event(NOW.plus(Duration.ofDays(5)), true, null);
        Event inactive = event(NOW.plus(Duration.ofDays(5)), false, null);
        Event past = event(NOW.minus(Duration.ofDays(5)), true, null);
        Event happeningNow = event(NOW.minus(Duration.ofHours(2)), true, null);
        happeningNow.setEndDate(NOW.plus(Duration.ofHours(2)));
        for (Event e : List.of(later, sooner, inactive, past, happeningNow)) {
            translate(e, "en", "Event " + e.getStartDate(), null);
        }

        List<TranslatedEventRow> rows = upcoming("en", "en");

        assertThat(rows).extracting(TranslatedEventRow::id)
                .containsExactly(happeningNow.getId(), sooner.getId(), later.getId());
    }

    @Test
    void findsOneActiveEventEvenIfItIsPast() {
        Event past = event(NOW.minus(Duration.ofDays(5)), true, null);
        Event inactive = event(NOW.plus(Duration.ofDays(5)), false, null);
        translate(past, "en", "Past", null);
        translate(inactive, "en", "Draft", null);

        assertThat(eventRepository.findTranslatedById(past.getId(), "en", "en")).isPresent();
        assertThat(eventRepository.findTranslatedById(inactive.getId(), "en", "en")).isEmpty();
    }

    private List<TranslatedEventRow> upcoming(String lang, String defaultLang) {
        entityManager.flush();
        return eventRepository.findUpcomingTranslated(lang, defaultLang, NOW);
    }

    private Event event(Instant start, boolean active, String countryCode) {
        Event event = new Event();
        event.setStartDate(start);
        event.setTimeZone("Europe/Madrid");
        event.setActive(active);
        if (countryCode != null) {
            event.setCountry(entityManager.getReference(Country.class, countryCode));
        }
        return eventRepository.save(event);
    }

    private void translate(Event event, String languageCode, String name, String description) {
        entityManager.persist(new EventTranslation(
                event, languageRepository.getReferenceById(languageCode), name, description));
    }
}
