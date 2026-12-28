package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.EventDetailResponse;
import com.lfae.api.models.dto.EventPlaceResponse;
import com.lfae.api.models.dto.EventSummaryResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventImage;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.RegistrationStatus;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.EventImageRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.storage.ImageUrls;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What the website receives about events, built from real rows: which ones, their order, their place
 * and the fallbacks. Against lfae_test; each test rolls back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PublicEventService.class, EventDays.class, CountryNameService.class, DisplayLanguageResolver.class, ImageUrls.class,
        PublicEventServiceTest.FixedClock.class})
@TestPropertySource(properties = "lfae.images.base-url=https://images.example.org")
class PublicEventServiceTest {

    // Sunday 11 July, 23:30 in Lisbon; in Madrid and Berlin it's already Monday
    private static final Instant NOW = Instant.parse("2027-07-11T22:30:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2027-07-11");
    private static final String FORM = "https://example.org/form";

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private PublicEventService service;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private EventImageRepository eventImageRepository;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void activateSpanish() {
        jdbcClient.sql("update languages set active = true where code = 'es'").update();
    }

    @Test
    void anEventStaysUntilItsLastDayIsOverInPortugal() {
        publish("ended", TODAY.minusDays(3), TODAY.minusDays(1));
        publish("yesterday", TODAY.minusDays(1), null);
        publish("ends-today", TODAY.minusDays(2), TODAY);
        publish("today", TODAY, null);
        forget();

        assertThat(slugs()).containsExactly("ends-today", "today");
        assertNotFound("ended");
        assertNotFound("yesterday");
        assertThat(service.findBySlug("ends-today", null).slug()).isEqualTo("ends-today");
    }

    @Test
    void draftsAndTheTrashAreNotOnTheWebsite() {
        Event draft = publish("draft", TODAY, null);
        draft.setPublished(false);
        Event trashed = publish("trashed", TODAY, null);
        trashed.moveToTrash(anEditor(), NOW);
        forget();

        assertThat(slugs()).isEmpty();
        assertNotFound("draft");
        assertNotFound("trashed");
        assertNotFound("nowhere");
    }

    @Test
    void theSoonestComesFirstAndOnTheSameDayTheEarliest() {
        publish("august", LocalDate.parse("2027-08-01"), null);
        publish("evening", TODAY, null).setDates(TODAY, null, LocalTime.of(20, 0), null);
        publish("morning", TODAY, null).setDates(TODAY, null, LocalTime.of(10, 0), null);
        publish("no-time", TODAY, null);
        forget();

        // Without a time, the event is the whole day: before the ones that start at an hour
        assertThat(slugs()).containsExactly("no-time", "morning", "evening", "august");
    }

    @Test
    void eachTextFallsBackOnItsOwn() {
        Event event = publish("conference", TODAY, null);
        event.setOwnPlace(country("PT"), "Lisboa", "Hotel Example", null);
        event.getTranslations().getFirst().setTexts("Conference", "Three days.", "One.\n\nTwo.", "Lisbon");
        event.getTranslations().add(new EventTranslation(event, language("es"), "Conferencia", null, null, null));
        forget();

        EventDetailResponse spanish = service.findBySlug("conference", "es");
        EventDetailResponse english = service.findBySlug("conference", "en");

        assertThat(spanish.title()).isEqualTo("Conferencia");
        assertThat(spanish.summary()).isEqualTo("Three days.");
        assertThat(spanish.description()).containsExactly("One.", "Two.");
        // The city never in English for a Spanish visitor
        assertThat(spanish.place().city()).isEqualTo("Lisboa");
        assertThat(english.place().city()).isEqualTo("Lisbon");
    }

    @Test
    void anEventAtItsOwnPlaceSendsIt() {
        Event event = publish("conference", TODAY, null);
        event.setOwnPlace(country("ES"), "Madrid", "Hotel Example", "Calle Example 1");
        event.setPosition(new BigDecimal("40.416775"), new BigDecimal("-3.703790"));
        forget();

        EventPlaceResponse place = service.findBySlug("conference", "es").place();

        assertThat(place.church()).isNull();
        assertThat(place.venue()).isEqualTo("Hotel Example");
        assertThat(place.address()).isEqualTo("Calle Example 1");
        assertThat(place.country().name()).isEqualTo("España");
        assertThat(place.latitude()).isEqualByComparingTo("40.416775");
    }

    @Test
    void anEventAtAChurchSendsTheChurchsPlace() {
        publish("youth-day", TODAY, null).setChurch(lisbon());
        forget();

        EventPlaceResponse place = service.findBySlug("youth-day", "en").place();
        EventPlaceResponse inList = service.findUpcoming("en").getFirst().place();

        assertThat(place.church().slug()).isEqualTo("lisboa");
        assertThat(place.church().name()).isEqualTo("Church in Lisbon");
        assertThat(place.venue()).isNull();
        assertThat(place.address()).isEqualTo("Rua Example 1");
        assertThat(place.city()).isEqualTo("Lisbon");
        assertThat(place.country().code()).isEqualTo("PT");
        assertThat(place.latitude()).isEqualByComparingTo("38.722252");
        assertThat(inList).isEqualTo(place);
    }

    @Test
    void aChurchInTheTrashIsNotLinked() {
        Church church = lisbon();
        church.moveToTrash(anEditor(), NOW);
        publish("youth-day", TODAY, null).setChurch(church);
        forget();

        EventPlaceResponse place = service.findBySlug("youth-day", "en").place();

        assertThat(place.church()).isNull();
        assertThat(place.city()).isEqualTo("Lisbon");
    }

    // The form's address is kept while registration is closed, but only the dashboard sees it
    @ParameterizedTest
    @EnumSource(RegistrationStatus.class)
    void theFormIsSentOnlyWhileRegistrationIsOpen(RegistrationStatus status) {
        publish("conference", TODAY, null).setRegistration(status, FORM);
        forget();

        EventDetailResponse event = service.findBySlug("conference", null);

        assertThat(event.registration()).isEqualTo(status);
        assertThat(event.registrationUrl()).isEqualTo(status == RegistrationStatus.OPEN ? FORM : null);
        assertThat(service.findUpcoming(null).getFirst().registrationUrl()).isEqualTo(event.registrationUrl());
    }

    @Test
    void theCoverComesWithItsUrlAndFramingAndIsNullWithoutOne() {
        Event event = publish("conference", TODAY, null);
        publish("without-cover", TODAY, null);
        Image cover = new Image("events/cover.webp", Image.WEBP, 1200, 800, 300_000, null, NOW);
        cover.getTranslations().add(new ImageTranslation(cover, language("en"), "People singing", null));
        cover.setFraming(new BigDecimal(20), new BigDecimal(30), new BigDecimal("1.5"));
        eventImageRepository.save(new EventImage(event, imageRepository.save(cover)));
        forget();

        List<EventSummaryResponse> list = service.findUpcoming("es");
        EventDetailResponse detail = service.findBySlug("conference", "es");

        assertThat(detail.cover().url()).isEqualTo("https://images.example.org/events/cover.webp");
        assertThat(detail.cover().alt()).isEqualTo("People singing");
        assertThat(detail.cover().framing().zoom()).isEqualByComparingTo("1.5");
        assertThat(list).extracting(EventSummaryResponse::cover).containsExactly(detail.cover(), null);
        assertThat(service.findBySlug("without-cover", null).cover()).isNull();
    }

    private List<String> slugs() {
        return service.findUpcoming(null).stream().map(EventSummaryResponse::slug).toList();
    }

    private void assertNotFound(String slug) {
        assertThatThrownBy(() -> service.findBySlug(slug, null)).isInstanceOf(ResourceNotFoundException.class);
    }

    private Event publish(String slug, LocalDate start, LocalDate end) {
        Event event = new Event(slug, start, null, NOW);
        event.setDates(start, end, null, null);
        event.setOwnPlace(country("ES"), "Madrid", null, null);
        event.setPublished(true);
        event.getTranslations().add(new EventTranslation(event, language("en"), slug, null, null, null));
        return eventRepository.save(event);
    }

    private Church lisbon() {
        Church church = new Church(ChurchType.CHURCH, "lisboa", country("PT"), "Lisboa", null, NOW);
        church.setAddress("Rua Example 1");
        church.setPosition(new BigDecimal("38.722252"), new BigDecimal("-9.139337"));
        church.getTranslations().add(new ChurchTranslation(church, language("en"), "Church in Lisbon", "Lisbon", null));
        return churchRepository.save(church);
    }

    private UUID anEditor() {
        return userRepository.save(new User("editor@example.com", "Editor", Role.EDITOR, null, NOW)).getId();
    }

    private Country country(String code) {
        return entityManager.getReference(Country.class, code);
    }

    private Language language(String code) {
        return entityManager.getReference(Language.class, code);
    }

    // Writes everything and empties Hibernate's cache, so the service reads from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
