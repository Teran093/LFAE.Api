package com.lfae.api.services;

import com.lfae.api.models.dto.TrashedChurchResponse;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchMeeting;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Consent;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.MeetingType;
import com.lfae.api.models.entities.MeetingTypeTranslation;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchImageRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ConsentRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.MeetingTypeRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.ImageTestBeans;
import com.lfae.api.support.TestImages;
import com.lfae.api.support.TestUsers;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The churches' trash: the list, restoring and deleting for good, with their activity lines. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ChurchTrashService.class, CountryNameService.class, DisplayLanguageResolver.class, ImageTestBeans.class})
class ChurchTrashServiceTest {

    private static final Instant CREATED = Instant.parse("2026-11-01T10:00:00Z");
    private static final Instant TRASHED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-23T10:00:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private ChurchTrashService service;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ConsentRepository consentRepository;

    @Autowired
    private MeetingTypeRepository meetingTypeRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private ChurchImageRepository churchImageRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Clock clock;

    private User editor;

    @BeforeEach
    void createEditor() {
        editor = TestUsers.save(userRepository, clock, Role.EDITOR);
    }

    @Test
    void theTrashListsOnlyTrashedChurchesTheNextToGoFirst() {
        church("lisboa", "PT", "Church in Lisbon", null);
        UUID porto = church("porto", "PT", "Church in Porto", Instant.parse("2026-12-10T10:00:00Z"));
        UUID madrid = church("madrid", "ES", "Church in Madrid", Instant.parse("2026-12-01T10:00:00Z"));
        forget();

        List<TrashedChurchResponse> trash = service.findAll("es");

        assertThat(trash).extracting(TrashedChurchResponse::id).containsExactly(madrid, porto);
        TrashedChurchResponse first = trash.getFirst();
        assertThat(first.slug()).isEqualTo("madrid");
        assertThat(first.name()).isEqualTo("Church in Madrid");
        assertThat(first.city()).isEqualTo("madrid");
        // The country in the dashboard's language
        assertThat(first.country().name()).isEqualTo("España");
        assertThat(first.deletedAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
        assertThat(first.deletedByName()).isEqualTo(editor.getDisplayName());
        // 90 days after it was trashed
        assertThat(first.purgeAt()).isEqualTo(Instant.parse("2027-03-01T10:00:00Z"));
    }

    @Test
    void anEmptyTrashIsAnEmptyList() {
        church("lisboa", "PT", "Church in Lisbon", null);
        forget();

        assertThat(service.findAll("en")).isEmpty();
    }

    @Test
    void restoringPutsTheChurchBackAsItWas() {
        UUID id = church("lisboa", "PT", "Church in Lisbon", TRASHED);
        forget();

        service.restore(editor.getId(), id);
        forget();

        Church restored = churchRepository.findById(id).orElseThrow();
        assertThat(restored.isInTrash()).isFalse();
        assertThat(restored.getDeletedBy()).isNull();
        assertThat(restored.getSlug()).isEqualTo("lisboa");
        // Restoring isn't editing
        assertThat(restored.getUpdatedAt()).isEqualTo(CREATED);
        assertOneLine(ActivityAction.RESTORE, id, "Church in Lisbon");
    }

    @Test
    void deletingForGoodKeepsTheConsentsWithTheChurchsName() {
        UUID id = church("lisboa", "PT", "Church in Lisbon", TRASHED);
        Church church = churchRepository.findById(id).orElseThrow();
        church.getMeetings().add(new ChurchMeeting(church, meetingType(), DayOfWeek.SUNDAY, LocalTime.of(10, 30)));
        consentRepository.save(Consent.forChurchContact(church, LocalDate.of(2026, 11, 1), "Signed form", editor.getId(), CREATED));
        Consent withdrawn = Consent.forChurchContact(church, LocalDate.of(2026, 10, 1), "Old form", editor.getId(), CREATED.minusSeconds(60));
        withdrawn.withdraw(editor.getId(), CREATED);
        consentRepository.save(withdrawn);
        forget();

        service.purge(editor.getId(), id);
        forget();

        assertThat(churchRepository.findById(id)).isEmpty();
        List<Consent> kept = consentRepository.findAll();
        assertThat(kept).hasSize(2).allSatisfy(consent -> {
            assertThat(consent.getChurch()).isNull();
            assertThat(consent.getChurchName()).isEqualTo("Church in Lisbon");
        });
        // The current one ends now; the withdrawn one keeps the date it ended
        assertThat(kept).extracting(Consent::getEndedAt).containsExactlyInAnyOrder(NOW, CREATED);
        assertOneLine(ActivityAction.PURGE, id, "Church in Lisbon");
    }

    @Test
    void deletingForGoodAlsoDeletesThePhotos() {
        UUID id = church("lisboa", "PT", "Church in Lisbon", TRASHED);
        Church church = churchRepository.findById(id).orElseThrow();
        Language english = entityManager.getReference(Language.class, "en");
        TestImages.cover(imageRepository, churchImageRepository, church, english, "The door", CREATED);
        TestImages.galleryPhoto(imageRepository, churchImageRepository, church, english, "A park", 0, CREATED);
        TestImages.galleryPhoto(imageRepository, churchImageRepository, church, english, "A hall", 1, CREATED);
        forget();

        // Before part 8.5 this was a 409: church_images doesn't let a church with photos go
        service.purge(editor.getId(), id);
        forget();

        assertThat(churchRepository.findById(id)).isEmpty();
        assertThat(churchImageRepository.findAll()).isEmpty();
        assertThat(imageRepository.findAll()).isEmpty();
        // One line for the church; deleting its photos writes none of its own
        assertOneLine(ActivityAction.PURGE, id, "Church in Lisbon");
    }

    @Test
    void deletingForGoodLeavesThePlaceToItsPastEvents() {
        UUID id = church("lisboa", "PT", "Church in Lisbon", TRASHED);
        Church church = churchRepository.findById(id).orElseThrow();
        church.setAddress("Rua Example 1");
        church.setPosition(new BigDecimal("38.722252"), new BigDecimal("-9.139337"));
        church.getTranslations().getFirst().setTexts("Church in Lisbon", "Lisbon", null);
        church.getTranslations().add(new ChurchTranslation(church, entityManager.getReference(Language.class, "es"), null, "Lisboa", null));
        UUID past = eventAt(church, "conference", false);
        UUID trashed = eventAt(church, "youth-day", true);
        forget();

        service.purge(editor.getId(), id);
        forget();

        assertThat(churchRepository.findById(id)).isEmpty();
        // The one in the trash too: it could still be restored
        for (UUID eventId : List.of(past, trashed)) {
            Event event = eventRepository.findById(eventId).orElseThrow();
            assertThat(event.getChurch()).isNull();
            assertThat(event.getVenue()).isEqualTo("Church in Lisbon");
            assertThat(event.getAddress()).isEqualTo("Rua Example 1");
            assertThat(event.getCity()).isEqualTo("lisboa");
            assertThat(event.getCountry().getCode()).isEqualTo("PT");
            assertThat(event.getLatitude()).isEqualByComparingTo("38.722252");
            assertThat(event.getLongitude()).isEqualByComparingTo("-9.139337");
            // The city in each language, next to the texts it already had
            assertThat(event.cityIn("en")).isEqualTo("Lisbon");
            assertThat(event.cityIn("es")).isEqualTo("Lisboa");
            assertThat(event.titleOrSlug("en")).isEqualTo("Conference");
            // A form opened before still says it's at the church: it's outdated
            assertThat(event.getVersion()).isEqualTo(2);
        }
        assertOneLine(ActivityAction.PURGE, id, "Church in Lisbon");
    }

    @Test
    void onlyAChurchInTheTrashCanBeRestoredOrDeletedForGood() {
        UUID id = church("lisboa", "PT", "Church in Lisbon", null);
        forget();

        assertThatThrownBy(() -> service.restore(editor.getId(), id)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.purge(editor.getId(), id)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.purge(editor.getId(), UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);

        assertThat(churchRepository.findById(id)).isPresent();
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    private UUID eventAt(Church church, String slug, boolean inTrash) {
        Event event = new Event(slug, LocalDate.of(2026, 11, 20), null, CREATED);
        event.setChurch(church);
        event.getTranslations().add(new EventTranslation(event, entityManager.getReference(Language.class, "en"),
                "Conference", null, null, null));
        if (inTrash) {
            event.moveToTrash(editor.getId(), TRASHED);
        }
        return eventRepository.save(event).getId();
    }

    private MeetingType meetingType() {
        MeetingType type = new MeetingType();
        type.getTranslations().add(new MeetingTypeTranslation(type, entityManager.getReference(Language.class, "en"), "Sunday service"));
        return meetingTypeRepository.save(type);
    }

    private void assertOneLine(ActivityAction action, UUID churchId, String churchName) {
        List<ActivityLog> lines = activityLogRepository.findAll();
        assertThat(lines).hasSize(1);
        ActivityLog line = lines.getFirst();
        assertThat(line.getAction()).isEqualTo(action);
        assertThat(line.getUserId()).isEqualTo(editor.getId());
        assertThat(line.getTargetType()).isEqualTo("church");
        assertThat(line.getTargetId()).isEqualTo(churchId.toString());
        assertThat(line.getTargetName()).isEqualTo(churchName);
        assertThat(line.getOccurredAt()).isEqualTo(NOW);
    }

    // trashedAt null keeps it out of the trash
    private UUID church(String slug, String countryCode, String englishName, Instant trashedAt) {
        Church church = new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, countryCode),
                slug, null, CREATED);
        church.getTranslations().add(new ChurchTranslation(church, entityManager.getReference(Language.class, "en"),
                englishName, null, null));
        if (trashedAt != null) {
            church.moveToTrash(editor.getId(), trashedAt);
        }
        return churchRepository.save(church).getId();
    }

    // Writes everything and empties Hibernate's cache, so the next read comes from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
