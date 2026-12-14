package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchMeeting;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.MeetingType;
import com.lfae.api.models.entities.MeetingTypeTranslation;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Meeting types and church meetings against the real V4_1 tables. Against lfae_test; each test
 * rolls back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class MeetingTypeRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    @Autowired
    private MeetingTypeRepository meetingTypeRepository;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void aTypeIsSavedWithItsNames() {
        MeetingType youth = newType(" Youth meeting ");
        youth.getTranslations().add(new MeetingTypeTranslation(youth, language("es"), "Reunión de jóvenes"));
        UUID id = meetingTypeRepository.saveAndFlush(youth).getId();
        entityManager.clear();

        MeetingType found = meetingTypeRepository.findById(id).orElseThrow();

        assertThat(found.getTranslations()).hasSize(2);
        assertThat(found.getTranslations())
                .extracting(MeetingTypeTranslation::getName)
                .contains("Youth meeting");
    }

    @Test
    void theWeekdayIsStoredAsItsIsoNumber() {
        MeetingType service = meetingTypeRepository.save(newType("Sunday service"));
        Church church = newChurch("lisboa");
        church.getMeetings().add(new ChurchMeeting(church, service, DayOfWeek.SUNDAY, LocalTime.of(10, 30)));
        church.getMeetings().add(new ChurchMeeting(church, service, DayOfWeek.MONDAY, LocalTime.of(19, 0)));
        UUID churchId = saveAndForget(church);

        List<Short> stored = jdbcClient
                .sql("select weekday from church_meetings where church_id = ? order by weekday")
                .param(churchId)
                .query(Short.class)
                .list();
        Church found = churchRepository.findById(churchId).orElseThrow();

        assertThat(stored).containsExactly((short) 1, (short) 7);
        assertThat(found.getMeetings())
                .extracting(ChurchMeeting::getWeekday)
                .containsExactlyInAnyOrder(DayOfWeek.MONDAY, DayOfWeek.SUNDAY);
    }

    @Test
    void countsEachChurchUsingATypeOnce() {
        MeetingType youth = meetingTypeRepository.save(newType("Youth meeting"));
        Church lisboa = newChurch("lisboa");
        lisboa.getMeetings().add(new ChurchMeeting(lisboa, youth, DayOfWeek.FRIDAY, LocalTime.of(20, 0)));
        lisboa.getMeetings().add(new ChurchMeeting(lisboa, youth, DayOfWeek.SATURDAY, LocalTime.of(18, 30)));
        Church porto = newChurch("porto");
        porto.getMeetings().add(new ChurchMeeting(porto, youth, DayOfWeek.SATURDAY, LocalTime.of(17, 0)));
        saveAndForget(lisboa);
        saveAndForget(porto);
        saveAndForget(newChurch("braga"));

        assertThat(meetingTypeRepository.countChurchesUsing(youth.getId())).isEqualTo(2);
        assertThat(meetingTypeRepository.findChurchesUsing(youth.getId()))
                .extracting(Church::getSlug)
                .containsExactlyInAnyOrder("lisboa", "porto");
    }

    @Test
    void removingAMeetingFromTheChurchDeletesIt() {
        MeetingType youth = meetingTypeRepository.save(newType("Youth meeting"));
        Church church = newChurch("lisboa");
        church.getMeetings().add(new ChurchMeeting(church, youth, DayOfWeek.FRIDAY, LocalTime.of(20, 0)));
        UUID churchId = saveAndForget(church);

        Church saved = churchRepository.findById(churchId).orElseThrow();
        saved.getMeetings().clear();
        saveAndForget(saved);

        assertThat(meetingTypeRepository.countChurchesUsing(youth.getId())).isZero();
    }

    @Test
    void aTypeInUseCantBeDeleted() {
        MeetingType youth = meetingTypeRepository.save(newType("Youth meeting"));
        Church church = newChurch("lisboa");
        church.getMeetings().add(new ChurchMeeting(church, youth, DayOfWeek.FRIDAY, LocalTime.of(20, 0)));
        saveAndForget(church);

        MeetingType inUse = meetingTypeRepository.findById(youth.getId()).orElseThrow();
        meetingTypeRepository.delete(inUse);

        assertThatThrownBy(() -> meetingTypeRepository.flush())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_church_meetings_type");
    }

    private MeetingType newType(String englishName) {
        MeetingType type = new MeetingType();
        type.getTranslations().add(new MeetingTypeTranslation(type, language("en"), englishName));
        return type;
    }

    private Church newChurch(String slug) {
        return new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, "PT"), slug, null, NOW);
    }

    private Language language(String code) {
        return entityManager.getReference(Language.class, code);
    }

    // Writes to the database and empties Hibernate's cache, so the next read really comes from the tables
    private UUID saveAndForget(Church church) {
        Church saved = churchRepository.saveAndFlush(church);
        entityManager.clear();
        return saved.getId();
    }
}
