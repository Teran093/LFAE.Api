package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchDetailResponse;
import com.lfae.api.models.dto.ChurchSummaryResponse;
import com.lfae.api.models.dto.ImageResponse;
import com.lfae.api.models.dto.MeetingResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchImage;
import com.lfae.api.models.entities.ChurchMeeting;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.MeetingType;
import com.lfae.api.models.entities.MeetingTypeTranslation;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ChurchImageRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.MeetingTypeRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.storage.ImageUrls;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What the website receives, built from real rows: the fallbacks, the filters, the order and the
 * images. Against lfae_test; each test rolls back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PublicChurchService.class, CountryNameService.class, DisplayLanguageResolver.class, ImageUrls.class})
@TestPropertySource(properties = "lfae.images.base-url=https://images.example.org")
class PublicChurchServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    @Autowired
    private PublicChurchService service;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private MeetingTypeRepository meetingTypeRepository;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private ChurchImageRepository churchImageRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcClient jdbcClient;

    private Church lisboa;

    @BeforeEach
    void activateSpanishAndCreateLisbon() {
        // Only English is active in the seed; German stays off, to check an inactive language too
        jdbcClient.sql("update languages set active = true where code = 'es'").update();

        lisboa = new Church(ChurchType.CHURCH, "lisboa", entityManager.getReference(Country.class, "PT"), "Lisboa", null, NOW);
        lisboa.getTranslations().add(new ChurchTranslation(lisboa, language("en"), "Church in Lisbon", "Lisbon",
                "First paragraph.\n\nSecond paragraph."));
        lisboa.getTranslations().add(new ChurchTranslation(lisboa, language("es"), "Iglesia en Lisboa", null, null));
        churchRepository.save(lisboa);
    }

    @Test
    void eachTextFallsBackOnItsOwn() {
        forget();

        ChurchDetailResponse spanish = service.findBySlug("lisboa", "es");
        ChurchDetailResponse german = service.findBySlug("lisboa", "de");
        ChurchDetailResponse english = service.findBySlug("lisboa", "en");

        // The name in Spanish; the city never in English for a Spanish visitor
        assertThat(spanish.name()).isEqualTo("Iglesia en Lisboa");
        assertThat(spanish.city()).isEqualTo("Lisboa");
        assertThat(spanish.description()).containsExactly("First paragraph.", "Second paragraph.");
        assertThat(spanish.country().name()).isEqualTo("Portugal");
        // German is inactive, so the whole answer is in the default language (English)
        assertThat(german.name()).isEqualTo("Church in Lisbon");
        assertThat(german.city()).isEqualTo("Lisbon");
        assertThat(english.city()).isEqualTo("Lisbon");
    }

    @Test
    void anUnknownLanguageGetsTheDefaultOne() {
        forget();

        assertThat(service.findBySlug("lisboa", "xx").name()).isEqualTo("Church in Lisbon");
        assertThat(service.findBySlug("lisboa", null).name()).isEqualTo("Church in Lisbon");
    }

    @Test
    void theListLeavesOutTheTrashAndSortsByCountryThenCity() {
        churchRepository.save(newChurch("sevilla", "ES", "Sevilla"));
        churchRepository.save(newChurch("avila", "ES", "Ávila"));
        churchRepository.save(newChurch("braga", "PT", "Braga"));
        Church trashed = newChurch("porto", "PT", "Porto");
        trashed.moveToTrash(userRepository.save(new User("editor@example.com", "Editor", Role.EDITOR, null, NOW)).getId(), NOW);
        churchRepository.save(trashed);
        forget();

        List<ChurchSummaryResponse> all = service.findAll(null, "es");

        // España before Portugal, Ávila before Sevilla (by its letters, not after Z)
        assertThat(all)
                .extracting(ChurchSummaryResponse::slug)
                .containsExactly("avila", "sevilla", "braga", "lisboa");
    }

    @Test
    void theListCanBeFilteredByCountry() {
        churchRepository.save(newChurch("sevilla", "ES", "Sevilla"));
        forget();

        assertThat(service.findAll("pt", "en"))
                .extracting(ChurchSummaryResponse::slug)
                .containsExactly("lisboa");
        assertThat(service.findAll("XX", "en")).isEmpty();
    }

    @Test
    void meetingsComeByWeekdayThenTimeWithTheirTypeTranslated() {
        MeetingType sundayService = newType("Sunday service", "Culto");
        MeetingType youth = newType("Youth meeting", null);
        lisboa.getMeetings().add(new ChurchMeeting(lisboa, sundayService, DayOfWeek.SUNDAY, LocalTime.of(10, 30)));
        lisboa.getMeetings().add(new ChurchMeeting(lisboa, youth, DayOfWeek.FRIDAY, LocalTime.of(20, 0)));
        lisboa.getMeetings().add(new ChurchMeeting(lisboa, sundayService, DayOfWeek.SUNDAY, LocalTime.of(9, 0)));
        forget();

        List<MeetingResponse> meetings = service.findBySlug("lisboa", "es").meetings();

        assertThat(meetings)
                .extracting(MeetingResponse::weekday)
                .containsExactly("friday", "sunday", "sunday");
        assertThat(meetings.get(1).startTime()).isEqualTo(LocalTime.of(9, 0));
        assertThat(meetings.get(1).type()).isEqualTo("Culto");
        // No Spanish name for this type: English
        assertThat(meetings.get(0).type()).isEqualTo("Youth meeting");
    }

    @Test
    void imagesComeWithTheirUrlTextsAndOrder() {
        Image cover = newImage("cover", "A church hall", null);
        Image second = newImage("second", "People singing", "Sunday service");
        Image first = newImage("first", "Young people reading", null);
        churchImageRepository.save(ChurchImage.cover(lisboa, cover));
        churchImageRepository.save(ChurchImage.galleryPhoto(lisboa, second, 1));
        churchImageRepository.save(ChurchImage.galleryPhoto(lisboa, first, 0));
        forget();

        ChurchDetailResponse detail = service.findBySlug("lisboa", "es");
        ChurchSummaryResponse inList = service.findAll(null, "es").getFirst();

        // The base URL had no trailing slash: the service adds it
        assertThat(detail.cover().url()).isEqualTo("https://images.example.org/churches/cover.webp");
        assertThat(detail.cover().alt()).isEqualTo("A church hall");
        assertThat(detail.gallery())
                .extracting(ImageResponse::alt)
                .containsExactly("Young people reading", "People singing");
        assertThat(detail.gallery().get(1).caption()).isEqualTo("Sunday service");
        assertThat(inList.cover().url()).isEqualTo(detail.cover().url());
    }

    @Test
    void aChurchWithoutContactOrImagesSendsNulls() {
        forget();

        ChurchDetailResponse detail = service.findBySlug("lisboa", "en");

        assertThat(detail.contact()).isNull();
        assertThat(detail.cover()).isNull();
        assertThat(detail.gallery()).isEmpty();
    }

    @Test
    void aChurchWithAContactSendsIt() {
        lisboa.setContact("Ana", "ana@example.org", null);
        forget();

        ChurchDetailResponse detail = service.findBySlug("lisboa", "en");

        assertThat(detail.contact().email()).isEqualTo("ana@example.org");
        assertThat(detail.contact().phone()).isNull();
    }

    @Test
    void aChurchInTheTrashOrAnUnknownSlugIsNotFound() {
        lisboa.moveToTrash(userRepository.save(new User("editor@example.com", "Editor", Role.EDITOR, null, NOW)).getId(), NOW);
        forget();

        assertThatThrownBy(() -> service.findBySlug("lisboa", "en")).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.findBySlug("nowhere", "en")).isInstanceOf(ResourceNotFoundException.class);
    }

    private Church newChurch(String slug, String countryCode, String city) {
        Church church = new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, countryCode),
                city, null, NOW);
        church.getTranslations().add(new ChurchTranslation(church, language("en"), "Church in " + city, null, null));
        return church;
    }

    private MeetingType newType(String englishName, String spanishName) {
        MeetingType type = new MeetingType();
        type.getTranslations().add(new MeetingTypeTranslation(type, language("en"), englishName));
        if (spanishName != null) {
            type.getTranslations().add(new MeetingTypeTranslation(type, language("es"), spanishName));
        }
        return meetingTypeRepository.save(type);
    }

    private Image newImage(String name, String englishAlt, String englishCaption) {
        Image image = new Image("churches/" + name + ".webp", Image.WEBP, 1200, 800, 300_000, null, NOW);
        image.getTranslations().add(new ImageTranslation(image, language("en"), englishAlt, englishCaption));
        return imageRepository.save(image);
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
