package com.lfae.api.services;

import com.lfae.api.exceptions.AppException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.TrashedEventResponse;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventImage;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.EventImageRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.ImageTestBeans;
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

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The events' trash: the list, restoring and deleting for good, with their activity lines. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({EventTrashService.class, EventDays.class, DisplayLanguageResolver.class, ImageTestBeans.class})
class EventTrashServiceTest {

    private static final Instant CREATED = Instant.parse("2027-05-01T10:00:00Z");
    private static final Instant TRASHED = Instant.parse("2027-06-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2027-07-01T10:00:00Z");
    private static final LocalDate PAST = LocalDate.parse("2027-05-20");
    private static final LocalDate TO_COME = LocalDate.parse("2027-07-09");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private EventTrashService service;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private EventImageRepository eventImageRepository;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Clock clock;

    private User owner;

    @BeforeEach
    void createOwner() {
        owner = TestUsers.save(userRepository, clock, Role.OWNER);
    }

    @Test
    void theTrashListsOnlyTrashedEventsTheNextToGoFirst() {
        event("camp", TO_COME, null, null);
        UUID later = event("youth-day", TO_COME, null, TRASHED.plusSeconds(60));
        UUID next = event("conference", TO_COME, null, TRASHED);

        List<TrashedEventResponse> trash = service.findAll("es");

        assertThat(trash).extracting(TrashedEventResponse::id).containsExactly(next, later);
        TrashedEventResponse first = trash.getFirst();
        assertThat(first.slug()).isEqualTo("conference");
        assertThat(first.title()).isEqualTo("Title of conference");
        assertThat(first.startDate()).isEqualTo(TO_COME);
        assertThat(first.deletedAt()).isEqualTo(TRASHED);
        assertThat(first.deletedByName()).isEqualTo(owner.getDisplayName());
        // 90 days after it was trashed
        assertThat(first.purgeAt()).isEqualTo(Instant.parse("2027-08-30T10:00:00Z"));
    }

    @Test
    void restoringPutsTheEventBackAsItWas() {
        UUID id = event("conference", TO_COME, null, TRASHED);

        service.restore(owner.getId(), id);
        forget();

        Event restored = eventRepository.findById(id).orElseThrow();
        assertThat(restored.isInTrash()).isFalse();
        assertThat(restored.isPublished()).isTrue();
        // Restoring isn't editing
        assertThat(restored.getUpdatedAt()).isEqualTo(CREATED);
        assertOneLine(ActivityAction.RESTORE, id);
    }

    @Test
    void anEventToComeWaitsForItsChurchToBeRestoredButAPastOneDoesNot() {
        Church church = church(TRASHED);
        UUID toCome = event("conference", TO_COME, church, TRASHED);
        UUID past = event("youth-day", PAST, church, TRASHED);

        assertThatThrownBy(() -> service.restore(owner.getId(), toCome))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo("EVENT_CHURCH_IN_TRASH"));
        service.restore(owner.getId(), past);
        forget();

        assertThat(eventRepository.findById(toCome).orElseThrow().isInTrash()).isTrue();
        assertThat(eventRepository.findById(past).orElseThrow().isInTrash()).isFalse();
    }

    @Test
    void anEventAtAChurchOnTheWebsiteIsRestored() {
        UUID id = event("conference", TO_COME, church(null), TRASHED);

        service.restore(owner.getId(), id);

        assertThat(eventRepository.findById(id).orElseThrow().isInTrash()).isFalse();
    }

    @Test
    void deletingForGoodTakesTheTextsAndTheCover() {
        UUID id = event("conference", TO_COME, null, TRASHED);
        Image image = imageRepository.save(new Image("events/a.webp", Image.WEBP, 40, 30, 640, null, CREATED));
        eventImageRepository.save(new EventImage(eventRepository.findById(id).orElseThrow(), image));
        forget();

        service.purge(owner.getId(), id);
        forget();

        assertThat(eventRepository.findById(id)).isEmpty();
        assertThat(eventImageRepository.findAll()).isEmpty();
        assertThat(imageRepository.findAll()).isEmpty();
        assertOneLine(ActivityAction.PURGE, id);
    }

    @Test
    void onlyAnEventInTheTrashCanBeRestoredOrDeletedForGood() {
        UUID id = event("conference", TO_COME, null, null);

        assertThatThrownBy(() -> service.restore(owner.getId(), id)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.purge(owner.getId(), id)).isInstanceOf(ResourceNotFoundException.class);

        assertThat(eventRepository.findById(id)).isPresent();
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    private void assertOneLine(ActivityAction action, UUID eventId) {
        assertThat(activityLogRepository.findAll()).singleElement().satisfies(line -> {
            assertThat(line.getAction()).isEqualTo(action);
            assertThat(line.getUserId()).isEqualTo(owner.getId());
            assertThat(line.getTargetType()).isEqualTo("event");
            assertThat(line.getTargetId()).isEqualTo(eventId.toString());
            assertThat(line.getTargetName()).isEqualTo("Title of conference");
        });
    }

    // church null: a place of its own. trashedAt null keeps it out of the trash
    private UUID event(String slug, LocalDate day, Church church, Instant trashedAt) {
        Event event = new Event(slug, day, null, CREATED);
        event.setPublished(true);
        if (church == null) {
            event.setOwnPlace(entityManager.getReference(Country.class, "ES"), "Madrid", null, null);
        } else {
            event.setChurch(church);
        }
        event.getTranslations().add(new EventTranslation(event, entityManager.getReference(Language.class, "en"),
                "Title of " + slug, null, null, null));
        if (trashedAt != null) {
            event.moveToTrash(owner.getId(), trashedAt);
        }
        eventRepository.save(event);
        entityManager.flush();
        return event.getId();
    }

    private Church church(Instant trashedAt) {
        Church church = new Church(ChurchType.CHURCH, "lisboa", entityManager.getReference(Country.class, "PT"), "Lisboa", null, CREATED);
        if (trashedAt != null) {
            church.moveToTrash(owner.getId(), trashedAt);
        }
        return churchRepository.save(church);
    }

    // Writes everything and empties Hibernate's cache, so the next read comes from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
