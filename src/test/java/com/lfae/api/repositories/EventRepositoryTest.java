package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventImage;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.RegistrationStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The Event entities against the real V5_0 tables: what Java saves is what it reads back.
 * Against lfae_test; each test rolls back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EventRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-28T10:00:00Z");
    private static final LocalDate FRIDAY = LocalDate.parse("2027-07-09");
    private static final LocalDate SUNDAY = LocalDate.parse("2027-07-11");
    private static final String FORM = "https://example.org/form";

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private EventImageRepository eventImageRepository;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void anEventIsSavedWithItsTextsAndItsOwnPlace() {
        Event event = newEvent();
        event.setDates(FRIDAY, SUNDAY, LocalTime.of(20, 0), LocalTime.of(13, 0));
        event.setOwnPlace(country("PT"), " Lisboa ", " Hotel Example ", " ");
        event.setPosition(new BigDecimal("38.722252"), new BigDecimal("-9.139337"));
        event.getTranslations().add(new EventTranslation(event, language("en"), " Conference ", "Three days", "One.\n\nTwo.", "Lisbon"));
        event.getTranslations().add(new EventTranslation(event, language("es"), "Conferencia", " ", null, null));

        Event found = saveAndReload(event);

        assertThat(found.getStartDate()).isEqualTo(FRIDAY);
        assertThat(found.getEndDate()).isEqualTo(SUNDAY);
        assertThat(found.getStartTime()).isEqualTo(LocalTime.of(20, 0));
        assertThat(found.getEndTime()).isEqualTo(LocalTime.of(13, 0));
        assertThat(found.getCity()).isEqualTo("Lisboa");
        assertThat(found.getCountry().getCode()).isEqualTo("PT");
        assertThat(found.getVenue()).isEqualTo("Hotel Example");
        assertThat(found.getAddress()).isNull();
        assertThat(found.getLatitude()).isEqualByComparingTo("38.722252");
        assertThat(found.getTranslations())
                .extracting(EventTranslation::getTitle, EventTranslation::getSummary, EventTranslation::getCity)
                .containsExactlyInAnyOrder(
                        tuple("Conference", "Three days", "Lisbon"),
                        tuple("Conferencia", null, null));
    }

    @Test
    void aNewEventIsADraftWithRegistrationComingSoon() {
        Event found = saveAndReload(newEvent());

        assertThat(found.isPublished()).isFalse();
        assertThat(found.getRegistration()).isEqualTo(RegistrationStatus.COMING_SOON);
        assertThat(found.getVersion()).isEqualTo(1);
    }

    @Test
    void movingAnEventToAChurchClearsItsOwnPlace() {
        Church church = churchRepository.save(new Church(ChurchType.CHURCH, "porto", country("PT"), "Porto", null, NOW));
        Event event = newEvent();
        event.setOwnPlace(country("ES"), "Madrid", "Hotel Example", "Calle 1");
        event.setPosition(BigDecimal.ONE, BigDecimal.ONE);

        event.setChurch(church);
        Event found = saveAndReload(event);

        assertThat(found.getChurch().getId()).isEqualTo(church.getId());
        assertThat(found.getCity()).isNull();
        assertThat(found.getLatitude()).isNull();
    }

    @Test
    void movingAnEventToItsOwnPlaceLeavesTheChurch() {
        Church church = churchRepository.save(new Church(ChurchType.CHURCH, "porto", country("PT"), "Porto", null, NOW));
        Event event = newEvent();
        event.setChurch(church);

        event.setOwnPlace(country("ES"), "Madrid", null, null);

        assertThat(saveAndReload(event).getChurch()).isNull();
    }

    @Test
    void anEventThatEndsTheDayItStartsHasNoEndDate() {
        Event event = newEvent();
        event.setDates(FRIDAY, FRIDAY, null, null);

        Event found = saveAndReload(event);

        assertThat(found.getEndDate()).isNull();
        assertThat(found.lastDay()).isEqualTo(FRIDAY);
    }

    @Test
    void theLastDayIsTheEndDateWhenThereIsOne() {
        Event event = newEvent();
        event.setDates(FRIDAY, SUNDAY, null, null);

        assertThat(event.lastDay()).isEqualTo(SUNDAY);
    }

    // The table refuses a status that Java knows and it doesn't
    @ParameterizedTest
    @EnumSource(RegistrationStatus.class)
    void everyRegistrationStatusIsStored(RegistrationStatus status) {
        Event event = newEvent();
        event.setRegistration(status, FORM);

        assertThat(saveAndReload(event).getRegistration()).isEqualTo(status);
    }

    @Test
    void anEventWithoutRegistrationKeepsNoForm() {
        Event event = newEvent();
        event.setRegistration(RegistrationStatus.NOT_NEEDED, FORM);

        assertThat(event.getRegistrationUrl()).isNull();
    }

    @Test
    void closingRegistrationKeepsTheForm() {
        Event event = newEvent();
        event.setRegistration(RegistrationStatus.CLOSED, " " + FORM + " ");

        assertThat(event.getRegistrationUrl()).isEqualTo(FORM);
    }

    @Test
    void anEventHasOneCoverAtMost() {
        Event event = eventRepository.save(newEvent());
        Image cover = imageRepository.save(newImage("one"));
        eventImageRepository.saveAndFlush(new EventImage(event, cover));

        assertThat(eventImageRepository.findByEvent_Id(event.getId())).map(EventImage::getImageId).contains(cover.getId());

        eventImageRepository.save(new EventImage(event, imageRepository.save(newImage("two"))));
        assertThatThrownBy(() -> eventImageRepository.flush())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_event_images_single_cover");
    }

    private Event newEvent() {
        Event event = new Event("conference", FRIDAY, null, NOW);
        event.setOwnPlace(country("ES"), "Madrid", null, null);
        return event;
    }

    private Image newImage(String name) {
        return new Image("events/" + name + ".webp", Image.WEBP, 1200, 800, 300_000, null, NOW);
    }

    private Country country(String code) {
        return entityManager.getReference(Country.class, code);
    }

    private Language language(String code) {
        return entityManager.getReference(Language.class, code);
    }

    // Empties Hibernate's cache, so the event really comes from the tables
    private Event saveAndReload(Event event) {
        UUID id = eventRepository.saveAndFlush(event).getId();
        entityManager.clear();
        return eventRepository.findById(id).orElseThrow();
    }
}
