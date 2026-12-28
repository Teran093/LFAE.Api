package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.models.dto.ChurchMeetingRequest;
import com.lfae.api.models.dto.ChurchMeetingResponse;
import com.lfae.api.models.dto.ChurchRequest;
import com.lfae.api.models.dto.ChurchTranslationRequest;
import com.lfae.api.models.entities.ChurchMeeting;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.MeetingType;
import com.lfae.api.models.entities.MeetingTypeTranslation;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.MeetingTypeRepository;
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
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A church's meetings, saved and read through the church form as the dashboard does. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DashboardChurchService.class, EventDays.class, ChurchContactService.class, ChurchMeetingService.class,
        CountryNameService.class, DisplayLanguageResolver.class, ImageTestBeans.class})
class ChurchMeetingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-23T10:00:00Z");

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
    private MeetingTypeRepository meetingTypeRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Clock clock;

    private UUID editorId;

    private UUID sundayService;

    private UUID youth;

    @BeforeEach
    void createEditorAndTypes() {
        editorId = TestUsers.save(userRepository, clock, Role.EDITOR).getId();
        sundayService = type("Sunday service");
        youth = type("Youth meeting");
    }

    @Test
    void theMeetingsAreSavedAndComeBackMondayFirst() {
        UUID id = service.create(editorId, form(List.of(
                meeting(sundayService, "sunday", 10, 30),
                meeting(youth, "friday", 20, 0),
                meeting(youth, "sunday", 18, 0)))).id();
        forget();

        assertThat(service.findById(id, Role.EDITOR).meetings()).containsExactly(
                new ChurchMeetingResponse(youth, "friday", LocalTime.of(20, 0)),
                new ChurchMeetingResponse(sundayService, "sunday", LocalTime.of(10, 30)),
                new ChurchMeetingResponse(youth, "sunday", LocalTime.of(18, 0)));
    }

    @Test
    void editingKeepsTheSameMeetingsAndReplacesTheRest() {
        UUID id = churchWith(List.of(meeting(sundayService, "sunday", 10, 30), meeting(youth, "friday", 20, 0)));
        UUID sundayRow = rowId(id, "Sunday service");

        service.update(editorId, id, form(List.of(meeting(sundayService, "sunday", 10, 30), meeting(youth, "saturday", 19, 0)), versionOf(id)));
        forget();

        assertThat(service.findById(id, Role.EDITOR).meetings()).containsExactly(
                new ChurchMeetingResponse(youth, "saturday", LocalTime.of(19, 0)),
                new ChurchMeetingResponse(sundayService, "sunday", LocalTime.of(10, 30)));
        // Unchanged meetings keep their row
        assertThat(rowId(id, "Sunday service")).isEqualTo(sundayRow);
        assertThat(activityLogRepository.findAll()).hasSize(1);
    }

    @Test
    void anEmptyListDeletesEveryMeeting() {
        UUID id = churchWith(List.of(meeting(sundayService, "sunday", 10, 30)));

        service.update(editorId, id, form(List.of(), versionOf(id)));
        forget();

        assertThat(service.findById(id, Role.EDITOR).meetings()).isEmpty();
    }

    @Test
    void theSameMeetingsInAnotherOrderChangeNothing() {
        UUID id = churchWith(List.of(meeting(sundayService, "sunday", 10, 30), meeting(youth, "friday", 20, 0)));

        service.update(editorId, id, form(List.of(meeting(youth, "friday", 20, 0), meeting(sundayService, "sunday", 10, 30)), versionOf(id)));
        forget();

        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void anUnknownTypeOrTheSameMeetingTwiceIsRefused() {
        UUID id = churchWith(List.of(meeting(sundayService, "sunday", 10, 30)));

        assertRefused("UNKNOWN_MEETING_TYPE",
                () -> service.update(editorId, id, form(List.of(meeting(UUID.randomUUID(), "sunday", 10, 30)), versionOf(id))));
        assertRefused("DUPLICATE_MEETING", () -> service.update(editorId, id,
                form(List.of(meeting(youth, "friday", 20, 0), meeting(youth, "friday", 20, 0)), versionOf(id))));
        forget();

        assertThat(service.findById(id, Role.EDITOR).meetings()).hasSize(1);
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    // Saved through the service, without its activity line, so each test sees only its own
    private UUID churchWith(List<ChurchMeetingRequest> meetings) {
        UUID id = service.create(editorId, form(meetings)).id();
        forget();
        activityLogRepository.deleteAllInBatch();
        return id;
    }

    private UUID rowId(UUID churchId, String typeName) {
        for (ChurchMeeting meeting : churchRepository.findById(churchId).orElseThrow().getMeetings()) {
            if (meeting.getMeetingType().getTranslations().getFirst().getName().equals(typeName)) {
                return meeting.getId();
            }
        }
        throw new AssertionError("No meeting of type " + typeName);
    }

    private UUID type(String englishName) {
        MeetingType type = new MeetingType();
        type.getTranslations().add(new MeetingTypeTranslation(type, entityManager.getReference(Language.class, "en"), englishName));
        return meetingTypeRepository.save(type).getId();
    }

    private static ChurchMeetingRequest meeting(UUID typeId, String weekday, int hour, int minute) {
        return new ChurchMeetingRequest(typeId, weekday, LocalTime.of(hour, minute));
    }

    // The version the form would have been opened with
    private Integer versionOf(UUID id) {
        return service.findById(id, Role.EDITOR).version();
    }

    private static ChurchRequest form(List<ChurchMeetingRequest> meetings) {
        return form(meetings, null);
    }

    private static ChurchRequest form(List<ChurchMeetingRequest> meetings, Integer version) {
        return new ChurchRequest(ChurchType.CHURCH, "lisboa", "PT", "Lisboa", null, null, null,
                List.of(new ChurchTranslationRequest("en", "Church in Lisbon", null, null)), null, meetings, version);
    }

    private static void assertRefused(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessValidationException.class,
                ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
    }

    // Writes everything and empties Hibernate's cache, so the next read comes from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
