package com.lfae.api.services;

import com.lfae.api.exceptions.AppException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchRequest;
import com.lfae.api.models.dto.ChurchTranslationRequest;
import com.lfae.api.models.dto.ChurchTranslationResponse;
import com.lfae.api.models.dto.DashboardChurchResponse;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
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

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the dashboard writes: creating, editing and trashing a church, the checks and the activity lines. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DashboardChurchService.class, EventDays.class, ChurchContactService.class, ChurchMeetingService.class, CountryNameService.class, DisplayLanguageResolver.class, ImageTestBeans.class})
class DashboardChurchServiceWriteTest {

    private static final Instant BEFORE = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private DashboardChurchService service;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Clock clock;

    private UUID editorId;

    @BeforeEach
    void createEditor() {
        editorId = TestUsers.save(userRepository, clock, Role.EDITOR).getId();
    }

    @Test
    void creatingSavesEveryFieldAndLogsOneLine() {
        // Spanish is inactive in the seed: its texts are saved anyway. French was left empty
        ChurchRequest request = request("lisboa", "PT", "Lisboa", List.of(
                texts("en", "Church in Lisbon", "Lisbon", "A description."),
                texts("es", "Iglesia en Lisboa", null, null),
                texts("fr", " ", null, "")));

        UUID id = service.create(editorId, request).id();
        forget();

        DashboardChurchResponse saved = service.findById(id, Role.EDITOR);
        assertThat(saved.type()).isEqualTo(ChurchType.CHURCH);
        assertThat(saved.slug()).isEqualTo("lisboa");
        assertThat(saved.countryCode()).isEqualTo("PT");
        assertThat(saved.city()).isEqualTo("Lisboa");
        assertThat(saved.address()).isEqualTo("Rua Example 1");
        assertThat(saved.latitude()).isEqualByComparingTo("38.7");
        assertThat(saved.longitude()).isEqualByComparingTo("-9.1");
        assertThat(saved.translations()).extracting(ChurchTranslationResponse::languageCode).containsExactly("en", "es");
        assertThat(saved.createdAt()).isEqualTo(NOW);
        assertThat(churchRepository.findById(id).orElseThrow().getCreatedBy()).isEqualTo(editorId);

        assertOneLine(ActivityAction.CREATE, id, "Church in Lisbon");
    }

    @Test
    void editingReplacesTheWholeForm() {
        UUID id = savedChurch("lisboa");

        ChurchRequest request = new ChurchRequest(ChurchType.MISSION_CENTER, "madrid", "ES", "Madrid", null, null, null,
                List.of(texts("en", "Church in Madrid", null, null), texts("de", null, null, "Ein Absatz.")), null, List.of(), 1);
        service.update(editorId, id, request);
        forget();

        DashboardChurchResponse saved = service.findById(id, Role.EDITOR);
        assertThat(saved.type()).isEqualTo(ChurchType.MISSION_CENTER);
        assertThat(saved.slug()).isEqualTo("madrid");
        assertThat(saved.countryCode()).isEqualTo("ES");
        assertThat(saved.city()).isEqualTo("Madrid");
        assertThat(saved.address()).isNull();
        assertThat(saved.latitude()).isNull();
        // English edited in place, Spanish deleted, German added
        assertThat(saved.translations()).containsExactly(
                new ChurchTranslationResponse("en", "Church in Madrid", null, null),
                new ChurchTranslationResponse("de", null, null, "Ein Absatz."));
        assertThat(saved.createdAt()).isEqualTo(BEFORE);
        assertThat(saved.updatedAt()).isEqualTo(NOW);
        assertThat(churchRepository.findById(id).orElseThrow().getUpdatedBy()).isEqualTo(editorId);

        assertOneLine(ActivityAction.UPDATE, id, "Church in Madrid");
    }

    @Test
    void changingOnlyATextCountsAsAnEdit() {
        UUID id = savedChurch("lisboa");

        service.update(editorId, id, request("lisboa", "PT", "Lisboa", List.of(
                texts("en", "Church in Lisbon", "Lisbon", null),
                texts("es", "Iglesia de Lisboa", null, null))));
        forget();

        assertThat(service.findById(id, Role.EDITOR).updatedAt()).isEqualTo(NOW);
        assertOneLine(ActivityAction.UPDATE, id, "Church in Lisbon");
    }

    @Test
    void savingTheSameFormChangesNothingAndLogsNothing() {
        UUID id = savedChurch("lisboa");

        // Its own slug isn't "taken", and 38.7 is the 38.700000 the table stores
        service.update(editorId, id, savedForm("lisboa"));
        forget();

        assertThat(service.findById(id, Role.EDITOR).updatedAt()).isEqualTo(BEFORE);
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void aFormOpenedBeforeAnotherPersonSavedIsRefused() {
        UUID id = savedChurch("lisboa");
        // Both open version 1; the first one saves
        int afterFirst = service.update(editorId, id, inCity("Lisboa norte", 1)).version();
        forget();

        assertRefused("CHURCH_CHANGED", () -> service.update(editorId, id, inCity("Lisboa sur", 1)));
        // Without a version there is no way to know: it counts as outdated
        assertRefused("CHURCH_CHANGED", () -> service.update(editorId, id, inCity("Lisboa sur", null)));
        forget();
        assertThat(service.findById(id, Role.EDITOR).city()).isEqualTo("Lisboa norte");
        assertThat(activityLogRepository.findAll()).hasSize(1);

        assertThat(afterFirst).isEqualTo(2);
        assertThat(service.update(editorId, id, inCity("Lisboa sur", 2)).version()).isEqualTo(3);
    }

    @Test
    void sendingAgainWhatWasAlreadySavedIsNotAConflict() {
        UUID id = savedChurch("lisboa");
        service.update(editorId, id, inCity("Lisboa norte", 1));
        forget();

        // The first answer got lost on the way, so the form still has version 1
        assertThat(service.update(editorId, id, inCity("Lisboa norte", 1)).version()).isEqualTo(2);
    }

    @Test
    void anOutdatedFormSaysSoBeforeAnyOtherProblem() {
        UUID id = savedChurch("lisboa");
        savedChurch("porto");
        service.update(editorId, id, inCity("Lisboa norte", 1));
        forget();

        assertRefused("CHURCH_CHANGED", () -> service.update(editorId, id, savedForm("porto")));
    }

    @Test
    void aSlugInUseIsAConflictThatSaysWhere() {
        savedChurch("lisboa");
        UUID porto = savedChurch("porto");
        UUID trashed = savedChurch("braga");
        churchRepository.findById(trashed).orElseThrow().moveToTrash(editorId, BEFORE);
        forget();

        assertRefused("CHURCH_SLUG_TAKEN", () -> service.create(editorId, savedForm("lisboa")));
        assertRefused("CHURCH_SLUG_TAKEN", () -> service.update(editorId, porto, savedForm("lisboa")));
        assertRefused("CHURCH_SLUG_IN_TRASH", () -> service.create(editorId, savedForm("braga")));
        assertRefused("CHURCH_SLUG_IN_TRASH", () -> service.update(editorId, porto, savedForm("braga")));

        forget();
        assertThat(service.findById(porto, Role.EDITOR).slug()).isEqualTo("porto");
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void wrongDataIsRefusedWithItsOwnCode() {
        ChurchTranslationRequest english = texts("en", "Church", null, null);

        assertRefused("CHURCH_NAME_REQUIRED", () -> create("PT", texts("es", "Iglesia", null, null)));
        assertRefused("CHURCH_NAME_REQUIRED", () -> create("PT", texts("en", null, "Lisbon", null)));
        assertRefused("UNKNOWN_COUNTRY", () -> create("XX", english));
        assertRefused("UNKNOWN_LANGUAGE", () -> create("PT", english, texts("xx", "Church", null, null)));
        assertRefused("DUPLICATE_LANGUAGE", () -> create("PT", english, english));

        assertThat(churchRepository.findAll()).isEmpty();
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void aChurchInTheTrashOrAnUnknownIdCannotBeEdited() {
        UUID id = savedChurch("lisboa");
        churchRepository.findById(id).orElseThrow().moveToTrash(editorId, BEFORE);
        forget();

        assertThatThrownBy(() -> service.update(editorId, id, savedForm("lisboa")))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.update(editorId, UUID.randomUUID(), savedForm("porto")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void movingToTheTrashHidesTheChurchAndKeepsItsData() {
        UUID id = savedChurch("lisboa");

        service.moveToTrash(editorId, id);
        forget();

        Church trashed = churchRepository.findById(id).orElseThrow();
        assertThat(trashed.getDeletedAt()).isEqualTo(NOW);
        assertThat(trashed.getDeletedBy()).isEqualTo(editorId);
        assertThat(trashed.getSlug()).isEqualTo("lisboa");
        assertThat(trashed.getTranslations()).hasSize(2);
        // Trashing isn't an edit
        assertThat(trashed.getUpdatedAt()).isEqualTo(BEFORE);

        assertThat(service.findAll("en")).isEmpty();
        assertThat(churchRepository.findBySlugAndDeletedAtIsNull("lisboa")).isEmpty();
        assertOneLine(ActivityAction.DELETE, id, "Church in Lisbon");
    }

    @Test
    void aChurchWithEventsNotOverYetCannotBeTrashed() {
        LocalDate today = LocalDate.ofInstant(NOW, ZoneOffset.UTC);
        UUID id = savedChurch("lisboa");
        UUID toCome = savedEvent("conference", id, today);
        savedEvent("youth-day", id, today.minusDays(1));

        // Its last day counts, and so does a draft
        assertRefused("CHURCH_HAS_EVENTS", () -> service.moveToTrash(editorId, id));

        // One that is over, or in the trash, doesn't stop it
        entityManager.find(Event.class, toCome).moveToTrash(editorId, BEFORE);
        forget();
        service.moveToTrash(editorId, id);
        assertThat(churchRepository.findById(id).orElseThrow().isInTrash()).isTrue();
    }

    @Test
    void aChurchInTheTrashOrAnUnknownIdCannotBeTrashed() {
        UUID id = savedChurch("lisboa");
        churchRepository.findById(id).orElseThrow().moveToTrash(editorId, BEFORE);
        forget();

        assertThatThrownBy(() -> service.moveToTrash(editorId, id))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.moveToTrash(editorId, UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
        forget();

        // The 90 days still count from the first time
        assertThat(churchRepository.findById(id).orElseThrow().getDeletedAt()).isEqualTo(BEFORE);
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void aChurchWithNoDefaultNameIsLoggedByItsCity() {
        UUID id = savedChurch("lisboa");
        churchRepository.findById(id).orElseThrow().getTranslations()
                .removeIf(translation -> translation.getLanguage().getCode().equals("en"));
        forget();

        service.moveToTrash(editorId, id);
        forget();

        assertOneLine(ActivityAction.DELETE, id, "Lisboa");
    }

    @Test
    void theSuggestedSlugSkipsTheOnesInUseEvenInTheTrash() {
        assertThat(service.suggestSlug("Madrid", "Madrid Centro")).isEqualTo("madrid");

        savedChurch("madrid");
        UUID trashed = savedChurch("madrid-centro");
        churchRepository.findById(trashed).orElseThrow().moveToTrash(editorId, BEFORE);
        forget();

        assertThat(service.suggestSlug("Madrid", "Madrid Centro")).isEqualTo("madrid-centro-2");
    }

    private void create(String countryCode, ChurchTranslationRequest... translations) {
        service.create(editorId, request("lisboa", countryCode, "Lisboa", List.of(translations)));
    }

    /** A church saved earlier, with exactly the values savedForm sends. */
    private UUID savedEvent(String slug, UUID churchId, LocalDate lastDay) {
        Event event = new Event(slug, lastDay.minusDays(2), null, BEFORE);
        event.setDates(lastDay.minusDays(2), lastDay, null, null);
        event.setChurch(churchRepository.findById(churchId).orElseThrow());
        entityManager.persist(event);
        forget();
        return event.getId();
    }

    private UUID savedChurch(String slug) {
        Church church = new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, "PT"), "Lisboa",
                null, BEFORE);
        church.setAddress("Rua Example 1");
        church.setPosition(new BigDecimal("38.7"), new BigDecimal("-9.1"));
        church.getTranslations().add(new ChurchTranslation(church, language("en"), "Church in Lisbon", "Lisbon", null));
        church.getTranslations().add(new ChurchTranslation(church, language("es"), "Iglesia en Lisboa", null, null));
        churchRepository.save(church);
        forget();
        return church.getId();
    }

    private static ChurchRequest savedForm(String slug) {
        return request(slug, "PT", "Lisboa", List.of(
                texts("en", "Church in Lisbon", "Lisbon", null),
                texts("es", "Iglesia en Lisboa", null, null)));
    }

    /** The saved form with another city, opened at this version. */
    private static ChurchRequest inCity(String city, Integer version) {
        ChurchRequest form = savedForm("lisboa");
        return new ChurchRequest(form.type(), form.slug(), form.countryCode(), city, form.address(),
                form.latitude(), form.longitude(), form.translations(), form.contact(), form.meetings(), version);
    }

    private static ChurchRequest request(String slug, String countryCode, String city,
                                         List<ChurchTranslationRequest> translations) {
        return new ChurchRequest(ChurchType.CHURCH, slug, countryCode, city, "Rua Example 1",
                new BigDecimal("38.7"), new BigDecimal("-9.1"), translations, null, List.of(), 1);
    }

    private static ChurchTranslationRequest texts(String language, String name, String city, String description) {
        return new ChurchTranslationRequest(language, name, city, description);
    }

    private static void assertRefused(String code, Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
    }

    private void assertOneLine(ActivityAction action, UUID churchId, String churchName) {
        List<ActivityLog> lines = activityLogRepository.findAll();
        assertThat(lines).hasSize(1);
        ActivityLog line = lines.getFirst();
        assertThat(line.getAction()).isEqualTo(action);
        assertThat(line.getUserId()).isEqualTo(editorId);
        assertThat(line.getTargetType()).isEqualTo("church");
        assertThat(line.getTargetId()).isEqualTo(churchId.toString());
        assertThat(line.getTargetName()).isEqualTo(churchName);
        assertThat(line.getOccurredAt()).isEqualTo(NOW);
    }

    private Language language(String code) {
        return entityManager.getReference(Language.class, code);
    }

    // Writes everything and empties Hibernate's cache, so the next read comes from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
