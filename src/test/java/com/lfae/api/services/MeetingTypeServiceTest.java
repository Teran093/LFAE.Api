package com.lfae.api.services;

import com.lfae.api.exceptions.AppException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchReferenceResponse;
import com.lfae.api.models.dto.MeetingTypeRequest;
import com.lfae.api.models.dto.MeetingTypeResponse;
import com.lfae.api.models.dto.MeetingTypeSummaryResponse;
import com.lfae.api.models.dto.MeetingTypeTranslationRequest;
import com.lfae.api.models.dto.MeetingTypeTranslationResponse;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchMeeting;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.MeetingType;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.UserRepository;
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
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The meeting types catalog: the list, one type, creating, renaming, replacing and deleting, with their log lines. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({MeetingTypeService.class, DisplayLanguageResolver.class})
class MeetingTypeServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-23T10:00:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private MeetingTypeService service;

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
    void creatingSavesTheNamesAndLogsOneLine() {
        // Spanish is inactive in the seed: its name is saved anyway. French was left empty
        MeetingTypeResponse created = service.create(editorId,
                request(names("es", "Reunión de jóvenes", "en", "Youth meeting", "fr", null)));
        forget();

        MeetingTypeResponse saved = service.findById(created.id());
        // The default language first, whatever order the form sent
        assertThat(saved.translations()).containsExactly(
                new MeetingTypeTranslationResponse("en", "Youth meeting"),
                new MeetingTypeTranslationResponse("es", "Reunión de jóvenes"));
        assertThat(saved.usedBy()).isEmpty();
        assertOneLine(ActivityAction.CREATE, created.id(), "Youth meeting");
    }

    @Test
    void theListIsInTheDashboardsLanguageWithItsChurchCount() {
        UUID youth = service.create(editorId, request(names("en", "Youth meeting", "es", "Reunión de jóvenes"))).id();
        service.create(editorId, request(names("en", "Bible study")));
        Church lisboa = churchWith("lisboa", youth);
        churchWith("porto", youth);
        lisboa.moveToTrash(editorId, NOW);
        forget();

        List<MeetingTypeSummaryResponse> list = service.findAll("es");

        // "Bible study" has no Spanish name: English instead. A Collator puts "B" before "R"
        assertThat(list).extracting(MeetingTypeSummaryResponse::name).containsExactly("Bible study", "Reunión de jóvenes");
        // The church in the trash counts: it still keeps the type from being deleted
        assertThat(list).extracting(MeetingTypeSummaryResponse::churchCount).containsExactly(0L, 2L);
    }

    @Test
    void oneTypeSaysWhichChurchesUseIt() {
        UUID youth = service.create(editorId, request(names("en", "Youth meeting"))).id();
        churchWith("porto", youth);
        churchWith("lisboa", youth);
        forget();

        assertThat(service.findById(youth).usedBy()).extracting(ChurchReferenceResponse::name)
                .containsExactly("Church in lisboa", "Church in porto");
    }

    @Test
    void renamingEditsTheNamesInPlace() {
        UUID id = service.create(editorId, request(names("en", "Youth meeting", "es", "Jóvenes"))).id();
        forget();
        activityLogRepository.deleteAllInBatch();

        service.update(editorId, id, request(names("en", "Youth service", "de", "Jugendgottesdienst")));
        forget();

        assertThat(service.findById(id).translations()).containsExactly(
                new MeetingTypeTranslationResponse("en", "Youth service"),
                new MeetingTypeTranslationResponse("de", "Jugendgottesdienst"));
        assertOneLine(ActivityAction.UPDATE, id, "Youth service");
    }

    @Test
    void savingTheSameNamesLogsNothing() {
        UUID id = service.create(editorId, request(names("en", "Youth meeting"))).id();
        forget();
        activityLogRepository.deleteAllInBatch();

        // Its own name isn't "taken"
        service.update(editorId, id, request(names("en", "Youth meeting")));

        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void aNameAnotherTypeHasIsAConflictInAnyLanguageIgnoringCase() {
        service.create(editorId, request(names("en", "Youth meeting", "es", "Jóvenes")));
        UUID other = service.create(editorId, request(names("en", "Bible study"))).id();
        forget();

        assertRefused("MEETING_TYPE_NAME_TAKEN", () -> service.create(editorId, request(names("en", "youth MEETING"))));
        assertRefused("MEETING_TYPE_NAME_TAKEN",
                () -> service.update(editorId, other, request(names("en", "Bible study", "es", "jóvenes"))));
        // Another type's name in another language: the Spanish list could show two "Youth meeting"
        assertRefused("MEETING_TYPE_NAME_TAKEN",
                () -> service.create(editorId, request(names("en", "Prayer", "es", "Youth meeting"))));
        // One type may repeat a name across its own languages
        service.create(editorId, request(names("en", "Culto", "es", "Culto", "pt", "Culto")));
    }

    @Test
    void wrongDataIsRefusedWithItsOwnCode() {
        assertRefused("MEETING_TYPE_NAME_REQUIRED", () -> service.create(editorId, request(names("es", "Jóvenes"))));
        assertRefused("UNKNOWN_LANGUAGE", () -> service.create(editorId, request(names("en", "Youth", "xx", "Youth"))));
        assertRefused("DUPLICATE_LANGUAGE", () -> service.create(editorId, request(names("en", "Youth", "en", "Young"))));

        assertThat(service.findAll("en")).isEmpty();
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void anUnknownTypeIsNotFound() {
        assertThatThrownBy(() -> service.findById(UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.update(editorId, UUID.randomUUID(), request(names("en", "Youth"))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void replacingMovesTheMeetingsDropsDuplicatesAndDeletesTheType() {
        UUID youth = service.create(editorId, request(names("en", "Youth meeting"))).id();
        UUID young = service.create(editorId, request(names("en", "Young people"))).id();
        // Lisbon has both at Sunday 10:30: after replacing, one is a duplicate
        Church lisboa = churchWith("lisboa", youth);
        lisboa.getMeetings().add(new ChurchMeeting(lisboa, entityManager.getReference(MeetingType.class, young),
                DayOfWeek.SUNDAY, LocalTime.of(10, 30)));
        lisboa.getMeetings().add(new ChurchMeeting(lisboa, entityManager.getReference(MeetingType.class, young),
                DayOfWeek.FRIDAY, LocalTime.of(20, 0)));
        Church porto = churchWith("porto", young);
        porto.moveToTrash(editorId, NOW);
        UUID lisboaId = lisboa.getId();
        UUID portoId = porto.getId();
        forget();
        activityLogRepository.deleteAllInBatch();

        service.replace(editorId, young, youth);
        forget();

        assertThat(meetingsOf(lisboaId)).containsExactlyInAnyOrder("Youth meeting SUNDAY 10:30", "Youth meeting FRIDAY 20:00");
        // The trash too: otherwise restoring it would bring back a deleted type
        assertThat(meetingsOf(portoId)).containsExactly("Youth meeting SUNDAY 10:30");
        assertThatThrownBy(() -> service.findById(young)).isInstanceOf(ResourceNotFoundException.class);
        assertOneLine(ActivityAction.DELETE, young, "Young people");
    }

    @Test
    void replacingNeedsAnotherTypeThatExists() {
        UUID youth = service.create(editorId, request(names("en", "Youth meeting"))).id();
        forget();
        activityLogRepository.deleteAllInBatch();

        assertRefused("SAME_MEETING_TYPE", () -> service.replace(editorId, youth, youth));
        assertRefused("UNKNOWN_MEETING_TYPE", () -> service.replace(editorId, youth, UUID.randomUUID()));
        assertThatThrownBy(() -> service.replace(editorId, UUID.randomUUID(), youth))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThat(service.findAll("en")).hasSize(1);
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void onlyATypeNobodyUsesCanBeDeleted() {
        UUID youth = service.create(editorId, request(names("en", "Youth meeting"))).id();
        UUID unused = service.create(editorId, request(names("en", "Bible study"))).id();
        // Even a church in the trash keeps it in use
        churchWith("lisboa", youth).moveToTrash(editorId, NOW);
        forget();
        activityLogRepository.deleteAllInBatch();

        assertRefused("MEETING_TYPE_IN_USE", () -> service.delete(editorId, youth));
        service.delete(editorId, unused);
        forget();

        assertThat(service.findAll("en")).extracting(MeetingTypeSummaryResponse::name).containsExactly("Youth meeting");
        assertOneLine(ActivityAction.DELETE, unused, "Bible study");
    }

    // "Youth meeting SUNDAY 10:30" for each meeting of the church, read from the tables
    private List<String> meetingsOf(UUID churchId) {
        List<String> result = new ArrayList<>();
        for (ChurchMeeting meeting : churchRepository.findById(churchId).orElseThrow().getMeetings()) {
            String type = meeting.getMeetingType().getTranslations().getFirst().getName();
            result.add(type + " " + meeting.getWeekday() + " " + meeting.getStartTime());
        }
        return result;
    }

    // A church with one Sunday meeting of this type
    private Church churchWith(String slug, UUID typeId) {
        Church church = new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, "PT"), slug, null, NOW);
        church.getTranslations().add(new ChurchTranslation(church, language("en"), "Church in " + slug, null, null));
        MeetingType type = entityManager.getReference(MeetingType.class, typeId);
        church.getMeetings().add(new ChurchMeeting(church, type, DayOfWeek.SUNDAY, LocalTime.of(10, 30)));
        return churchRepository.save(church);
    }

    private static MeetingTypeRequest request(List<MeetingTypeTranslationRequest> names) {
        return new MeetingTypeRequest(names);
    }

    // Pairs of language and name: names("en", "Youth", "es", "Jóvenes")
    private static List<MeetingTypeTranslationRequest> names(String... pairs) {
        List<MeetingTypeTranslationRequest> result = new ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.add(new MeetingTypeTranslationRequest(pairs[i], pairs[i + 1]));
        }
        return result;
    }

    private void assertOneLine(ActivityAction action, UUID typeId, String typeName) {
        List<ActivityLog> lines = activityLogRepository.findAll();
        assertThat(lines).hasSize(1);
        ActivityLog line = lines.getFirst();
        assertThat(line.getAction()).isEqualTo(action);
        assertThat(line.getUserId()).isEqualTo(editorId);
        assertThat(line.getTargetType()).isEqualTo("meeting_type");
        assertThat(line.getTargetId()).isEqualTo(typeId.toString());
        assertThat(line.getTargetName()).isEqualTo(typeName);
        assertThat(line.getOccurredAt()).isEqualTo(NOW);
    }

    private static void assertRefused(String code, Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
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
