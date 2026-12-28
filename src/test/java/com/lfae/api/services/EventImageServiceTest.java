package com.lfae.api.services;

import com.lfae.api.exceptions.AppException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.CoverUploadRequest;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.ImageFramingDto;
import com.lfae.api.models.dto.ImageTranslationRequest;
import com.lfae.api.models.dto.ImageTranslationResponse;
import com.lfae.api.models.dto.ImageUpdateRequest;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.ImageTestBeans;
import com.lfae.api.support.InMemoryImageStorage;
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

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * An event's cover: uploading, replacing, editing and deleting it, with the activity lines. The checks
 * of the file itself are the churches' (ImageService): see ChurchImageServiceTest.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ImageTestBeans.class, DisplayLanguageResolver.class})
class EventImageServiceTest {

    private static final Instant BEFORE = Instant.parse("2027-06-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2027-07-01T10:00:00Z");
    private static final ImageFramingDto FRAMING =
            new ImageFramingDto(new BigDecimal("30.5"), new BigDecimal("12"), new BigDecimal("1.25"));

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private EventImageService service;

    @Autowired
    private InMemoryImageStorage storage;

    @Autowired
    private EventRepository eventRepository;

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

    private UUID userId;
    private UUID eventId;

    @BeforeEach
    void createEvent() {
        // The storage bean lives as long as the cached context: start each test empty
        storage.keys().clear();
        userId = TestUsers.save(userRepository, clock, Role.CONTRIBUTOR).getId();
        eventId = savedEvent("conference");
    }

    @Test
    void uploadingSavesTheFileItsTextsAndItsFraming() throws IOException {
        DashboardImageResponse response = service.upload(userId, eventId, cover("People singing", FRAMING), photo());
        forget();

        assertThat(storage.keys()).singleElement().satisfies(key -> {
            assertThat(key).matches("events/[0-9a-f-]{36}\\.webp");
            assertThat(response.url()).endsWith(key);
            assertThat(storage.get(key)).isEqualTo(photo());
        });
        assertThat(service.findCover(eventId).id()).isEqualTo(response.id());
        assertThat(response.width()).isEqualTo(40);
        assertThat(response.framing().focusX()).isEqualByComparingTo("30.5");
        assertThat(response.framing().zoom()).isEqualByComparingTo("1.25");
        assertThat(response.translations()).containsExactly(new ImageTranslationResponse("en", "People singing", null));
        assertEdited(1);
    }

    @Test
    void anotherPhotoReplacesTheCover() throws IOException {
        UUID first = service.upload(userId, eventId, cover("Old", FRAMING), photo()).id();
        forget();

        DashboardImageResponse second = service.upload(userId, eventId, cover("New", null), photo());
        forget();

        assertThat(imageRepository.findById(first)).isEmpty();
        assertThat(service.findCover(eventId).id()).isEqualTo(second.id());
        // It starts in the middle, not with the old photo's framing
        assertThat(second.framing().focusX()).isEqualByComparingTo("50");
        assertEdited(2);
    }

    @Test
    void aRefusedPhotoLeavesTheOldOne() throws IOException {
        UUID old = service.upload(userId, eventId, cover("Old", null), photo()).id();
        forget();

        assertRefused("IMAGE_NOT_WEBP", cover("New", null), "<svg></svg>".getBytes(StandardCharsets.UTF_8));
        assertRefused("IMAGE_ALT_REQUIRED", new CoverUploadRequest(List.of(), null), photo());
        assertRefused("COVER_CAPTION_NOT_ALLOWED",
                new CoverUploadRequest(List.of(new ImageTranslationRequest("en", "New", "A caption")), null), photo());

        assertThat(service.findCover(eventId).id()).isEqualTo(old);
        assertThat(storage.keys()).hasSize(1);
        assertEdited(1);
    }

    @Test
    void editingSavesTextsAndFramingButNotTheSameOnesTwice() throws IOException {
        UUID imageId = service.upload(userId, eventId, cover("People singing", null), photo()).id();
        forget();

        ImageUpdateRequest changes = new ImageUpdateRequest(List.of(new ImageTranslationRequest("en", "A choir", null)), FRAMING);
        service.update(userId, eventId, imageId, changes);
        forget();
        service.update(userId, eventId, imageId, changes);
        forget();

        DashboardImageResponse saved = service.findCover(eventId);
        assertThat(saved.translations()).containsExactly(new ImageTranslationResponse("en", "A choir", null));
        assertThat(saved.framing().focusY()).isEqualByComparingTo("12");
        // The upload and one edit
        assertEdited(2);
    }

    @Test
    void deletingLeavesTheEventWithoutACover() throws IOException {
        UUID imageId = service.upload(userId, eventId, cover("People singing", null), photo()).id();
        forget();

        service.delete(userId, eventId, imageId);
        forget();

        assertThat(service.findCover(eventId)).isNull();
        assertThat(imageRepository.findById(imageId)).isEmpty();
        assertEdited(2);
    }

    @Test
    void onlyTheEventsOwnCoverIsFound() throws IOException {
        UUID other = savedEvent("youth-day");
        UUID imageId = service.upload(userId, eventId, cover("People singing", null), photo()).id();
        forget();
        ImageUpdateRequest changes = new ImageUpdateRequest(List.of(new ImageTranslationRequest("en", "A choir", null)), null);

        assertNotFound(() -> service.update(userId, other, imageId, changes));
        assertNotFound(() -> service.delete(userId, other, imageId));
        // A cover replaced meanwhile: its texts never end up on the new photo
        assertNotFound(() -> service.update(userId, eventId, UUID.randomUUID(), changes));
    }

    @Test
    void anEventInTheTrashIsNotFound() throws IOException {
        UUID imageId = service.upload(userId, eventId, cover("People singing", null), photo()).id();
        eventRepository.findById(eventId).orElseThrow().moveToTrash(userId, NOW);
        forget();
        byte[] file = photo();

        assertNotFound(() -> service.upload(userId, eventId, cover("New", null), file));
        assertNotFound(() -> service.delete(userId, eventId, imageId));
        assertNotFound(() -> service.update(userId, eventId, imageId,
                new ImageUpdateRequest(List.of(new ImageTranslationRequest("en", "A choir", null)), null)));
    }

    private void assertRefused(String code, CoverUploadRequest request, byte[] file) {
        assertThatThrownBy(() -> service.upload(userId, eventId, request, file))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
    }

    private static void assertNotFound(Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(ResourceNotFoundException.class);
    }

    /** One "edited the event" line per change, and a form opened before is still up to date. */
    private void assertEdited(int times) {
        Event event = eventRepository.findById(eventId).orElseThrow();
        assertThat(event.getVersion()).isEqualTo(1);
        assertThat(event.getUpdatedAt()).isEqualTo(NOW);
        assertThat(event.getUpdatedBy()).isEqualTo(userId);
        List<ActivityLog> lines = activityLogRepository.findAll();
        assertThat(lines).hasSize(times).allSatisfy(line -> {
            assertThat(line.getAction()).isEqualTo(ActivityAction.UPDATE);
            assertThat(line.getTargetType()).isEqualTo("event");
            assertThat(line.getTargetId()).isEqualTo(eventId.toString());
            assertThat(line.getTargetName()).isEqualTo("Conference");
            assertThat(line.getUserId()).isEqualTo(userId);
        });
    }

    private static CoverUploadRequest cover(String englishAltText, ImageFramingDto framing) {
        return new CoverUploadRequest(List.of(new ImageTranslationRequest("en", englishAltText, null)), framing);
    }

    private UUID savedEvent(String slug) {
        Event event = new Event(slug, LocalDate.parse("2027-07-09"), null, BEFORE);
        event.setOwnPlace(entityManager.getReference(Country.class, "ES"), "Madrid", null, null);
        event.getTranslations().add(new EventTranslation(event, entityManager.getReference(Language.class, "en"),
                "Conference", null, null, null));
        eventRepository.save(event);
        forget();
        return event.getId();
    }

    private static byte[] photo() throws IOException {
        try (InputStream in = EventImageServiceTest.class.getResourceAsStream("/images/lossy-40x30.webp")) {
            assertThat(in).isNotNull();
            return in.readAllBytes();
        }
    }

    // Writes everything and empties Hibernate's cache, so the next read comes from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
