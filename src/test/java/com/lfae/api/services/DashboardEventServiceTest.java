package com.lfae.api.services;

import com.lfae.api.exceptions.AppException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.CoverUploadRequest;
import com.lfae.api.models.dto.DashboardEventResponse;
import com.lfae.api.models.dto.DashboardEventSummaryResponse;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.DuplicateEventRequest;
import com.lfae.api.models.dto.EventPlaceDto;
import com.lfae.api.models.dto.EventRequest;
import com.lfae.api.models.dto.EventTranslationDto;
import com.lfae.api.models.dto.ImageFramingDto;
import com.lfae.api.models.dto.ImageTranslationRequest;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.RegistrationStatus;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.EventRepository;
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
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The events in the dashboard: the list, creating, editing, publishing and duplicating, the checks and the activity lines. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ImageTestBeans.class, DashboardEventService.class, EventDays.class, CountryNameService.class, DisplayLanguageResolver.class})
class DashboardEventServiceTest {

    private static final Instant BEFORE = Instant.parse("2027-06-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2027-07-01T10:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2027-07-01");
    private static final LocalDate FRIDAY = LocalDate.parse("2027-07-09");
    private static final LocalDate SUNDAY = LocalDate.parse("2027-07-11");
    private static final String FORM = "https://example.org/form";
    private static final EventPlaceDto MADRID =
            new EventPlaceDto("Hotel Example", "Calle 1", "Madrid", "ES", new BigDecimal("40.4"), new BigDecimal("-3.7"));
    private static final EventTranslationDto ENGLISH = new EventTranslationDto("en", "Conference", "Three days.", null, null);

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private DashboardEventService service;

    @Autowired
    private EventImageService eventImageService;

    @Autowired
    private InMemoryImageStorage storage;

    @Autowired
    private EventRepository eventRepository;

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

    private UUID userId;

    @BeforeEach
    void createContributor() {
        // The storage bean lives as long as the cached context: start each test empty
        storage.keys().clear();
        userId = TestUsers.save(userRepository, clock, Role.CONTRIBUTOR).getId();
    }

    // --- Creating ---

    @Test
    void creatingSavesEveryFieldAsADraftAndLogsOneLine() {
        EventRequest request = new EventRequest("conference", FRIDAY, SUNDAY, LocalTime.of(20, 0), LocalTime.of(13, 0),
                null, MADRID, RegistrationStatus.OPEN, FORM, List.of(
                new EventTranslationDto("es", "Conferencia", null, "Uno.", null),
                ENGLISH,
                new EventTranslationDto("fr", " ", null, "", null)), null);

        UUID id = service.create(userId, request).id();
        forget();

        DashboardEventResponse saved = service.findById(id);
        assertThat(saved.published()).isFalse();
        assertThat(saved.slug()).isEqualTo("conference");
        assertThat(saved.startDate()).isEqualTo(FRIDAY);
        assertThat(saved.endDate()).isEqualTo(SUNDAY);
        assertThat(saved.startTime()).isEqualTo(LocalTime.of(20, 0));
        assertThat(saved.endTime()).isEqualTo(LocalTime.of(13, 0));
        assertThat(saved.churchId()).isNull();
        assertThat(saved.place().venue()).isEqualTo("Hotel Example");
        assertThat(saved.place().address()).isEqualTo("Calle 1");
        assertThat(saved.place().city()).isEqualTo("Madrid");
        assertThat(saved.place().countryCode()).isEqualTo("ES");
        assertThat(saved.place().latitude()).isEqualByComparingTo("40.4");
        assertThat(saved.registration()).isEqualTo(RegistrationStatus.OPEN);
        assertThat(saved.registrationUrl()).isEqualTo(FORM);
        // English first; French was left empty
        assertThat(saved.translations()).containsExactly(ENGLISH, new EventTranslationDto("es", "Conferencia", null, "Uno.", null));
        assertThat(saved.version()).isEqualTo(1);
        assertThat(saved.createdAt()).isEqualTo(NOW);
        assertThat(eventRepository.findById(id).orElseThrow().getCreatedBy()).isEqualTo(userId);
        assertLines(id, "Conference", ActivityAction.CREATE);
    }

    @Test
    void anEventAtAChurchKeepsNoCityOfItsOwn() {
        UUID church = savedChurch("porto");
        EventRequest request = form("youth-day", church, null, 1,
                new EventTranslationDto("en", "Youth day", null, null, "Oporto"),
                new EventTranslationDto("es", null, null, null, "Oporto"));

        UUID id = service.create(userId, request).id();
        forget();

        DashboardEventResponse saved = service.findById(id);
        assertThat(saved.churchId()).isEqualTo(church);
        assertThat(saved.place()).isNull();
        // Spanish only had the city, so nothing is left of it
        assertThat(saved.translations()).containsExactly(new EventTranslationDto("en", "Youth day", null, null, null));
    }

    @Test
    void wrongDataIsRefusedWithItsOwnCode() {
        UUID trashedChurch = savedChurch("porto");
        churchRepository.findById(trashedChurch).orElseThrow().moveToTrash(userId, BEFORE);
        forget();
        EventPlaceDto nowhere = new EventPlaceDto(null, null, "City", "XX", null, null);

        assertRefused("EVENT_TITLE_REQUIRED", () -> create(null, MADRID, new EventTranslationDto("es", "Conferencia", null, null, null)));
        assertRefused("EVENT_TITLE_REQUIRED", () -> create(null, MADRID, new EventTranslationDto("en", null, "Summary", null, null)));
        assertRefused("UNKNOWN_COUNTRY", () -> create(null, nowhere, ENGLISH));
        assertRefused("UNKNOWN_CHURCH", () -> create(UUID.randomUUID(), null, ENGLISH));
        assertRefused("UNKNOWN_CHURCH", () -> create(trashedChurch, null, ENGLISH));
        assertRefused("UNKNOWN_LANGUAGE", () -> create(null, MADRID, ENGLISH, new EventTranslationDto("xx", "A", null, null, null)));
        assertRefused("DUPLICATE_LANGUAGE", () -> create(null, MADRID, ENGLISH, ENGLISH));

        assertThat(eventRepository.findAll()).isEmpty();
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void aSlugInUseIsAConflictThatSaysWhere() {
        savedEvent("conference");
        UUID other = savedEvent("other");
        trash(savedEvent("old"));

        assertRefused("EVENT_SLUG_TAKEN", () -> service.create(userId, savedForm("conference")));
        assertRefused("EVENT_SLUG_TAKEN", () -> service.update(userId, other, savedForm("conference")));
        assertRefused("EVENT_SLUG_IN_TRASH", () -> service.create(userId, savedForm("old")));
        assertRefused("EVENT_SLUG_IN_TRASH", () -> service.update(userId, other, savedForm("old")));
    }

    // --- Editing ---

    @Test
    void editingReplacesTheWholeFormAndKeepsItPublished() {
        UUID id = savedEvent("conference");
        eventRepository.findById(id).orElseThrow().setPublished(true);
        UUID church = savedChurch("porto");

        EventRequest request = new EventRequest("youth-day", SUNDAY, null, null, null, church, null,
                RegistrationStatus.NOT_NEEDED, null, List.of(
                new EventTranslationDto("en", "Youth day", null, null, null),
                new EventTranslationDto("de", null, "Ein Tag.", null, null)), 1);
        int version = service.update(userId, id, request).version();
        forget();

        DashboardEventResponse saved = service.findById(id);
        assertThat(saved.slug()).isEqualTo("youth-day");
        assertThat(saved.startDate()).isEqualTo(SUNDAY);
        assertThat(saved.endDate()).isNull();
        assertThat(saved.startTime()).isNull();
        assertThat(saved.churchId()).isEqualTo(church);
        assertThat(saved.place()).isNull();
        assertThat(saved.registration()).isEqualTo(RegistrationStatus.NOT_NEEDED);
        assertThat(saved.registrationUrl()).isNull();
        // English edited in place, Spanish deleted, German added
        assertThat(saved.translations()).containsExactly(
                new EventTranslationDto("en", "Youth day", null, null, null),
                new EventTranslationDto("de", null, "Ein Tag.", null, null));
        assertThat(saved.published()).isTrue();
        assertThat(saved.updatedAt()).isEqualTo(NOW);
        assertThat(version).isEqualTo(2);
        assertThat(eventRepository.findById(id).orElseThrow().getUpdatedBy()).isEqualTo(userId);
        assertLines(id, "Youth day", ActivityAction.UPDATE);
    }

    @Test
    void savingTheSameFormChangesNothingAndLogsNothing() {
        UUID id = savedEvent("conference");

        // Its own slug isn't "taken", and 40.4 is the 40.400000 the table stores
        service.update(userId, id, savedForm("conference"));
        forget();

        assertThat(service.findById(id).updatedAt()).isEqualTo(BEFORE);
        assertThat(service.findById(id).version()).isEqualTo(1);
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    // Each one alone is an edit: a field forgotten in the comparison would be lost without a word
    @Test
    void everyFieldCountsAsAnEdit() {
        UUID church = savedChurch("porto");
        EventRequest f = savedForm("conference");
        List<EventRequest> edits = List.of(
                savedForm("renamed"),
                new EventRequest(f.slug(), FRIDAY.minusDays(1), f.endDate(), f.startTime(), f.endTime(), null, f.place(), f.registration(), FORM, f.translations(), 1),
                new EventRequest(f.slug(), f.startDate(), null, f.startTime(), null, null, f.place(), f.registration(), FORM, f.translations(), 1),
                new EventRequest(f.slug(), f.startDate(), f.endDate(), LocalTime.NOON, f.endTime(), null, f.place(), f.registration(), FORM, f.translations(), 1),
                new EventRequest(f.slug(), f.startDate(), f.endDate(), f.startTime(), null, null, f.place(), f.registration(), FORM, f.translations(), 1),
                new EventRequest(f.slug(), f.startDate(), f.endDate(), f.startTime(), f.endTime(), church, null, f.registration(), FORM, f.translations(), 1),
                inPlace(new EventPlaceDto(null, "Calle 1", "Madrid", "ES", MADRID.latitude(), MADRID.longitude())),
                inPlace(new EventPlaceDto("Hotel Example", null, "Madrid", "ES", MADRID.latitude(), MADRID.longitude())),
                inPlace(new EventPlaceDto("Hotel Example", "Calle 1", "Toledo", "ES", MADRID.latitude(), MADRID.longitude())),
                inPlace(new EventPlaceDto("Hotel Example", "Calle 1", "Madrid", "PT", MADRID.latitude(), MADRID.longitude())),
                inPlace(new EventPlaceDto("Hotel Example", "Calle 1", "Madrid", "ES", BigDecimal.ONE, MADRID.longitude())),
                inPlace(new EventPlaceDto("Hotel Example", "Calle 1", "Madrid", "ES", MADRID.latitude(), BigDecimal.ONE)),
                new EventRequest(f.slug(), f.startDate(), f.endDate(), f.startTime(), f.endTime(), null, f.place(), RegistrationStatus.CLOSED, FORM, f.translations(), 1),
                new EventRequest(f.slug(), f.startDate(), f.endDate(), f.startTime(), f.endTime(), null, f.place(), f.registration(), FORM + "2", f.translations(), 1),
                form("conference", null, MADRID, 1, ENGLISH),
                form("conference", null, MADRID, 1, ENGLISH, new EventTranslationDto("es", "Otra", null, null, null)),
                form("conference", null, MADRID, 1, ENGLISH, new EventTranslationDto("es", "Conferencia", "Nuevo", null, null)),
                form("conference", null, MADRID, 1, ENGLISH, new EventTranslationDto("es", "Conferencia", null, "Nuevo", null)),
                form("conference", null, MADRID, 1, ENGLISH, new EventTranslationDto("es", "Conferencia", null, null, "Nuevo")));

        UUID id = savedEvent("conference");
        for (int i = 0; i < edits.size(); i++) {
            // Version 0 is outdated, so an edit is refused; only an unchanged form would pass
            EventRequest edit = edits.get(i);
            EventRequest outdated = new EventRequest(edit.slug(), edit.startDate(), edit.endDate(), edit.startTime(), edit.endTime(),
                    edit.churchId(), edit.place(), edit.registration(), edit.registrationUrl(), edit.translations(), 0);
            assertThatThrownBy(() -> service.update(userId, id, outdated)).as("edit number " + i)
                    .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo("EVENT_CHANGED"));
        }
    }

    @Test
    void aFormOpenedBeforeAnotherPersonSavedIsRefused() {
        UUID id = savedEvent("conference");
        EventRequest first = form("first", null, MADRID, 1, ENGLISH);
        service.update(userId, id, first);
        forget();

        assertRefused("EVENT_CHANGED", () -> service.update(userId, id, savedForm("second")));
        assertRefused("EVENT_CHANGED", () -> service.update(userId, id, form("second", null, MADRID, null, ENGLISH)));
        // The same save sent twice, because the first answer got lost
        assertThat(service.update(userId, id, first).version()).isEqualTo(2);
        assertThat(service.findById(id).slug()).isEqualTo("first");
    }

    @Test
    void aPastEventKeepsAChurchThatWentToTheTrash() {
        UUID church = savedChurch("porto");
        UUID id = savedEvent("youth-day", TODAY.minusDays(1));
        eventRepository.findById(id).orElseThrow().setChurch(churchRepository.findById(church).orElseThrow());
        churchRepository.findById(church).orElseThrow().moveToTrash(userId, BEFORE);
        forget();

        service.update(userId, id, new EventRequest("renamed", TODAY.minusDays(1), null, null, null, church, null,
                RegistrationStatus.CLOSED, null, List.of(ENGLISH), 1));

        assertThat(service.findById(id).slug()).isEqualTo("renamed");
    }

    @Test
    void anEventInTheTrashOrAnUnknownIdIsNotFound() {
        UUID id = savedEvent("conference");
        trash(id);

        for (UUID missing : List.of(id, UUID.randomUUID())) {
            assertThatThrownBy(() -> service.findById(missing)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> service.update(userId, missing, savedForm("conference"))).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> service.setPublished(userId, missing, true)).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // --- Publishing ---

    @Test
    void publishingAndTakingBackAreLoggedOnceEach() {
        UUID id = savedEvent("conference");

        service.setPublished(userId, id, true);
        service.setPublished(userId, id, true);
        forget();
        assertThat(service.findById(id).published()).isTrue();
        // The form others have open still saves
        assertThat(service.findById(id).version()).isEqualTo(1);

        service.setPublished(userId, id, false);
        service.setPublished(userId, id, false);
        forget();
        assertThat(service.findById(id).published()).isFalse();
        assertLines(id, "Conference", ActivityAction.PUBLISH, ActivityAction.UNPUBLISH);
    }

    @Test
    void anEventWithoutAnEnglishTitleIsLoggedByItsSlug() {
        UUID id = savedEvent("conference");
        eventRepository.findById(id).orElseThrow().getTranslations().clear();
        forget();

        service.setPublished(userId, id, true);

        assertLines(id, "conference", ActivityAction.PUBLISH);
    }

    // --- The list ---

    @Test
    void theListShowsWhatIsComingFirstAndThenTheLatestPastOnes() {
        savedEvent("past-old", TODAY.minusDays(30));
        savedEvent("later", TODAY.plusDays(9));
        savedEvent("past-recent", TODAY.minusDays(1));
        savedEvent("today", TODAY);
        trash(savedEvent("trashed", TODAY));

        List<DashboardEventSummaryResponse> list = service.findAll("en");

        assertThat(list).extracting(DashboardEventSummaryResponse::slug)
                .containsExactly("today", "later", "past-recent", "past-old");
        assertThat(list).extracting(DashboardEventSummaryResponse::over).containsExactly(false, false, true, true);
    }

    @Test
    void theListSaysWhereEachEventIsInTheDashboardsLanguage() {
        service.create(userId, form("a-church", savedChurch("lisboa"), null, null, ENGLISH));
        service.create(userId, form("own-place", null, MADRID, null, ENGLISH,
                new EventTranslationDto("es", "Conferencia", null, null, null)));
        forget();

        List<DashboardEventSummaryResponse> list = service.findAll("es");

        assertThat(list.get(0).church()).isEqualTo("Church in Lisbon");
        assertThat(list.get(0).city()).isEqualTo("Lisboa");
        assertThat(list.get(0).country().code()).isEqualTo("PT");
        assertThat(list.get(0).title()).isEqualTo("Conference");
        assertThat(list.get(1).church()).isNull();
        assertThat(list.get(1).city()).isEqualTo("Madrid");
        assertThat(list.get(1).country().name()).isEqualTo("España");
        assertThat(list.get(1).title()).isEqualTo("Conferencia");
    }

    // --- The slug ---

    @Test
    void theSuggestedSlugAddsTheYearOnlyWhenItHelps() {
        assertThat(service.suggestSlug("Youth Day", 2027)).isEqualTo("youth-day");
        assertThat(service.suggestSlug("  ", 2027)).isNull();
        assertThat(service.suggestSlug(null, null)).isNull();

        savedEvent("youth-day");
        savedEvent("conference-2027");
        assertThat(service.suggestSlug("Youth Day", 2028)).isEqualTo("youth-day-2028");
        assertThat(service.suggestSlug("Youth Day", null)).isEqualTo("youth-day-2");
        // The title already says the year
        assertThat(service.suggestSlug("Conference 2027", 2027)).isEqualTo("conference-2027-2");
        trash(savedEvent("youth-day-2028"));
        assertThat(service.suggestSlug("Youth Day", 2028)).isEqualTo("youth-day-2028-2");
    }

    @Test
    void aPastEventCannotMoveToNewDatesAtAChurchInTheTrash() {
        UUID churchId = savedChurch("lisboa");
        UUID id = savedEvent("conference", TODAY.minusDays(3));
        eventRepository.findById(id).orElseThrow().setChurch(churchRepository.findById(churchId).orElseThrow());
        churchRepository.findById(churchId).orElseThrow().moveToTrash(userId, BEFORE);
        forget();

        assertRefused("EVENT_CHURCH_IN_TRASH", () -> service.update(userId, id, form("conference", churchId, null, 1, ENGLISH)));
    }

    // --- The trash ---

    @Test
    void movingToTheTrashHidesTheEventAndKeepsItsData() {
        UUID id = savedEvent("conference");

        service.moveToTrash(userId, id);
        forget();

        Event trashed = eventRepository.findById(id).orElseThrow();
        assertThat(trashed.getDeletedAt()).isEqualTo(NOW);
        assertThat(trashed.getDeletedBy()).isEqualTo(userId);
        assertThat(trashed.getSlug()).isEqualTo("conference");
        assertThat(trashed.getTranslations()).hasSize(2);
        // Trashing isn't an edit
        assertThat(trashed.getUpdatedAt()).isEqualTo(BEFORE);
        assertThat(service.findAll("en")).isEmpty();
        // Its 90 days never start again
        assertThatThrownBy(() -> service.moveToTrash(userId, id)).isInstanceOf(ResourceNotFoundException.class);
        assertLines(id, "Conference", ActivityAction.DELETE);
    }

    // --- Duplicating ---

    @Test
    void duplicatingMakesADraftOnTheNewDatesWithTheTextsAndThePlace() {
        UUID original = savedEvent("conference");
        eventRepository.findById(original).orElseThrow().setPublished(true);
        forget();

        DashboardEventResponse copy = service.duplicate(userId, original,
                new DuplicateEventRequest(LocalDate.parse("2028-07-07"), LocalDate.parse("2028-07-09")));
        forget();

        assertThat(service.findById(copy.id())).isEqualTo(copy);
        assertThat(copy.id()).isNotEqualTo(original);
        assertThat(copy.published()).isFalse();
        assertThat(copy.version()).isEqualTo(1);
        // Last year's event has the plain slug
        assertThat(copy.slug()).isEqualTo("conference-2028");
        assertThat(copy.startDate()).isEqualTo("2028-07-07");
        assertThat(copy.endDate()).isEqualTo("2028-07-09");
        assertThat(copy.startTime()).isEqualTo(LocalTime.of(20, 0));
        assertThat(copy.endTime()).isEqualTo(LocalTime.of(13, 0));
        // The old form is for the old event
        assertThat(copy.registration()).isEqualTo(RegistrationStatus.COMING_SOON);
        assertThat(copy.registrationUrl()).isNull();
        assertThat(copy.cover()).isNull();

        DashboardEventResponse source = service.findById(original);
        assertThat(copy.place()).isEqualTo(source.place());
        assertThat(copy.translations()).isEqualTo(source.translations()).hasSize(2);
        assertThat(source.published()).isTrue();
        assertThat(source.startDate()).isEqualTo(FRIDAY);
        assertLines(copy.id(), "Conference", ActivityAction.CREATE);
    }

    @Test
    void aDuplicateOfOneDayDropsAnEndTimeThatNoLongerFits() {
        // From Friday at 20:00 to Sunday at 13:00
        UUID original = savedEvent("conference");

        DashboardEventResponse copy = service.duplicate(userId, original, new DuplicateEventRequest(LocalDate.parse("2028-07-07"), null));
        forget();

        assertThat(copy.startTime()).isEqualTo(LocalTime.of(20, 0));
        assertThat(copy.endTime()).isNull();
    }

    @Test
    void aDuplicateKeepsTheChurchAndThatNoRegistrationIsNeeded() {
        UUID churchId = savedChurch("lisboa");
        UUID original = savedEvent("conference");
        Event event = eventRepository.findById(original).orElseThrow();
        event.setChurch(churchRepository.findById(churchId).orElseThrow());
        event.setRegistration(RegistrationStatus.NOT_NEEDED, null);
        forget();

        DashboardEventResponse copy = service.duplicate(userId, original, nextYear());
        forget();

        assertThat(copy.churchId()).isEqualTo(churchId);
        assertThat(copy.place()).isNull();
        assertThat(copy.registration()).isEqualTo(RegistrationStatus.NOT_NEEDED);

        // A past event may be at a church that went to the trash since: a new one can't
        churchRepository.findById(churchId).orElseThrow().moveToTrash(userId, BEFORE);
        forget();
        assertRefused("EVENT_CHURCH_IN_TRASH", () -> service.duplicate(userId, original, nextYear()));
    }

    @Test
    void aDuplicateHasItsOwnCopyOfTheCover() throws IOException {
        UUID original = savedEvent("conference");
        ImageFramingDto framing = new ImageFramingDto(new BigDecimal("30.5"), new BigDecimal("12"), new BigDecimal("1.25"));
        DashboardImageResponse cover = eventImageService.upload(userId, original,
                new CoverUploadRequest(List.of(new ImageTranslationRequest("en", "People singing", null)), framing), photo());
        forget();
        String originalKey = storage.keys().iterator().next();

        DashboardImageResponse copy = service.duplicate(userId, original, nextYear()).cover();
        forget();

        assertThat(copy.id()).isNotEqualTo(cover.id());
        assertThat(copy.url()).isNotEqualTo(cover.url());
        assertThat(copy.width()).isEqualTo(40);
        assertThat(copy.translations()).isEqualTo(cover.translations());
        assertThat(copy.framing().focusX()).isEqualByComparingTo("30.5");
        assertThat(copy.framing().focusY()).isEqualByComparingTo("12");
        assertThat(copy.framing().zoom()).isEqualByComparingTo("1.25");
        assertThat(storage.keys()).hasSize(2).contains(originalKey)
                .allSatisfy(key -> assertThat(storage.get(key)).isEqualTo(photo()));
        // The original keeps its own
        assertThat(service.findById(original).cover().id()).isEqualTo(cover.id());
    }

    @Test
    void aCoverWhoseFileIsMissingDoesNotStopTheDuplicate() throws IOException {
        UUID original = savedEvent("conference");
        eventImageService.upload(userId, original,
                new CoverUploadRequest(List.of(new ImageTranslationRequest("en", "People singing", null)), null), photo());
        forget();
        storage.keys().clear();

        assertThat(service.duplicate(userId, original, nextYear()).cover()).isNull();
    }

    @Test
    void aTitleThatGivesNoSlugUsesTheOriginals() {
        UUID original = savedEvent("conference");
        eventRepository.findById(original).orElseThrow().getTranslations().getFirst().setTexts("大会", null, null, null);
        forget();

        assertThat(service.duplicate(userId, original, nextYear()).slug()).isEqualTo("conference-2028");
    }

    @Test
    void anEventInTheTrashCannotBeDuplicated() {
        UUID original = savedEvent("conference");
        trash(original);

        assertThatThrownBy(() -> service.duplicate(userId, original, nextYear())).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void savingTheFormAnswersWithTheCover() throws IOException {
        UUID id = savedEvent("conference");
        UUID cover = eventImageService.upload(userId, id,
                new CoverUploadRequest(List.of(new ImageTranslationRequest("en", "People singing", null)), null), photo()).id();
        forget();

        assertThat(service.update(userId, id, savedForm("renamed")).cover().id()).isEqualTo(cover);
    }

    private static DuplicateEventRequest nextYear() {
        return new DuplicateEventRequest(LocalDate.parse("2028-07-07"), LocalDate.parse("2028-07-09"));
    }

    private static byte[] photo() throws IOException {
        try (InputStream in = DashboardEventServiceTest.class.getResourceAsStream("/images/lossy-40x30.webp")) {
            assertThat(in).isNotNull();
            return in.readAllBytes();
        }
    }

    private void create(UUID churchId, EventPlaceDto place, EventTranslationDto... translations) {
        service.create(userId, form("conference", churchId, place, null, translations));
    }

    private static EventRequest form(String slug, UUID churchId, EventPlaceDto place, Integer version, EventTranslationDto... translations) {
        return new EventRequest(slug, FRIDAY, SUNDAY, LocalTime.of(20, 0), LocalTime.of(13, 0), churchId, place,
                RegistrationStatus.OPEN, FORM, List.of(translations), version);
    }

    private static EventRequest inPlace(EventPlaceDto place) {
        return form("conference", null, place, 1, ENGLISH, new EventTranslationDto("es", "Conferencia", null, null, null));
    }

    private static EventRequest savedForm(String slug) {
        return form(slug, null, MADRID, 1, ENGLISH, new EventTranslationDto("es", "Conferencia", null, null, null));
    }

    private UUID savedEvent(String slug, LocalDate day) {
        UUID id = savedEvent(slug);
        eventRepository.findById(id).orElseThrow().setDates(day, null, null, null);
        forget();
        return id;
    }

    /** An event saved earlier, with exactly the values savedForm sends. */
    private UUID savedEvent(String slug) {
        Event event = new Event(slug, FRIDAY, null, BEFORE);
        event.setDates(FRIDAY, SUNDAY, LocalTime.of(20, 0), LocalTime.of(13, 0));
        event.setOwnPlace(entityManager.getReference(Country.class, "ES"), "Madrid", "Hotel Example", "Calle 1");
        event.setPosition(new BigDecimal("40.4"), new BigDecimal("-3.7"));
        event.setRegistration(RegistrationStatus.OPEN, FORM);
        event.getTranslations().add(new EventTranslation(event, language("en"), "Conference", "Three days.", null, null));
        event.getTranslations().add(new EventTranslation(event, language("es"), "Conferencia", null, null, null));
        eventRepository.save(event);
        forget();
        return event.getId();
    }

    private UUID savedChurch(String slug) {
        Church church = new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, "PT"), "Lisboa", null, BEFORE);
        church.getTranslations().add(new ChurchTranslation(church, language("en"), "Church in Lisbon", "Lisbon", null));
        churchRepository.save(church);
        forget();
        return church.getId();
    }

    private void trash(UUID id) {
        eventRepository.findById(id).orElseThrow().moveToTrash(userId, BEFORE);
        forget();
    }

    private static void assertRefused(String code, Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
    }

    private void assertLines(UUID eventId, String title, ActivityAction... actions) {
        entityManager.flush();
        List<ActivityLog> lines = activityLogRepository.findAll();
        assertThat(lines).extracting(ActivityLog::getAction).containsExactlyInAnyOrder(actions);
        assertThat(lines).allSatisfy(line -> {
            assertThat(line.getUserId()).isEqualTo(userId);
            assertThat(line.getTargetType()).isEqualTo("event");
            assertThat(line.getTargetId()).isEqualTo(eventId.toString());
            assertThat(line.getTargetName()).isEqualTo(title);
            assertThat(line.getOccurredAt()).isEqualTo(NOW);
        });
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
