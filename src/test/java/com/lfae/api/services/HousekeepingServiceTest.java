package com.lfae.api.services;

import com.lfae.api.models.dto.HousekeepingResult;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Consent;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.LoginRejectionReason;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ConsentRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.TestUsers;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The weekly clean-up's deletes, with rows on both sides of each limit. Against lfae_test; the
 * service's transactions join the test's, so everything rolls back.
 */
@SpringBootTest
@Transactional
class HousekeepingServiceTest {

    @Autowired
    private HousekeepingService housekeepingService;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private ConsentRepository consentRepository;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Clock clock;

    @Test
    void deletesActivityLinesOlderThanTwoYears() {
        Instant twoYearsAgo = clock.instant().atZone(ZoneOffset.UTC).minusYears(2).toInstant();
        Long tooOld = line(twoYearsAgo.minus(Duration.ofDays(1)));
        Long justTooOld = line(twoYearsAgo.minus(Duration.ofMinutes(5)));
        Long justKept = line(twoYearsAgo.plus(Duration.ofMinutes(5)));
        Long recent = line(clock.instant().minus(Duration.ofDays(30)));

        HousekeepingResult result = housekeepingService.run();

        assertThat(result.activityLinesDeleted()).isEqualTo(2);
        assertThat(activityLogRepository.findAllById(List.of(tooOld, justTooOld, justKept, recent)))
                .extracting(ActivityLog::getId)
                .containsExactlyInAnyOrder(justKept, recent);
    }

    @Test
    void deletesExpiredSessionsWithTheirAttributes() {
        long now = clock.instant().toEpochMilli();
        String expired = session(now - 60_000);
        String justExpired = session(now - 1);
        String alive = session(now + 600_000);

        HousekeepingResult result = housekeepingService.run();

        assertThat(result.sessionsDeleted()).isEqualTo(2);
        assertThat(jdbcClient.sql("SELECT primary_id FROM spring_session").query(String.class).list())
                .containsExactly(alive);
        // ON DELETE CASCADE: no attribute is left without its session
        assertThat(jdbcClient.sql("SELECT DISTINCT session_primary_id FROM spring_session_attributes")
                .query(String.class).list())
                .containsExactly(alive)
                .doesNotContain(expired, justExpired);
    }

    @Test
    void runningTwiceDeletesNothingTheSecondTime() {
        line(clock.instant().atZone(ZoneOffset.UTC).minusYears(3).toInstant());
        session(clock.instant().toEpochMilli() - 60_000);

        housekeepingService.run();

        assertThat(housekeepingService.run()).isEqualTo(new HousekeepingResult(0, 0, 0, 0, 0, 0, 0));
    }

    @Test
    void deletesChurchesTrashedMoreThan90DaysAgo() {
        Instant now = clock.instant();
        UUID tooOld = church("braga", now.minus(Duration.ofDays(91)));
        UUID justKept = church("porto", now.minus(Duration.ofDays(89)));
        UUID notTrashed = church("lisboa", null);

        HousekeepingResult result = housekeepingService.run();

        assertThat(result.churchesPurged()).isEqualTo(1);
        assertThat(churchRepository.findAllById(List.of(tooOld, justKept, notTrashed)))
                .extracting(Church::getId)
                .containsExactlyInAnyOrder(justKept, notTrashed);
        // One PURGE line with no user: nobody in the dashboard did it
        assertThat(activityLogRepository.findAll()).singleElement().satisfies(line -> {
            assertThat(line.getAction()).isEqualTo(ActivityAction.PURGE);
            assertThat(line.getUserId()).isNull();
            assertThat(line.getTargetId()).isEqualTo(tooOld.toString());
            assertThat(line.getTargetName()).isEqualTo("Church in braga");
        });
    }

    @Test
    void deletesEventsTrashedMoreThan90DaysAgo() {
        Instant now = clock.instant();
        UUID tooOld = event("conference", now.minus(Duration.ofDays(91)));
        UUID justKept = event("youth-day", now.minus(Duration.ofDays(89)));
        UUID notTrashed = event("camp", null);

        HousekeepingResult result = housekeepingService.run();

        assertThat(result.eventsPurged()).isEqualTo(1);
        assertThat(eventRepository.findAllById(List.of(tooOld, justKept, notTrashed)))
                .extracting(Event::getId)
                .containsExactlyInAnyOrder(justKept, notTrashed);
        assertThat(activityLogRepository.findAll()).singleElement().satisfies(line -> {
            assertThat(line.getAction()).isEqualTo(ActivityAction.PURGE);
            assertThat(line.getUserId()).isNull();
            assertThat(line.getTargetId()).isEqualTo(tooOld.toString());
        });
    }

    @Test
    void deletesConsentsEndedMoreThanTwoYearsAgo() {
        Instant twoYearsAgo = clock.instant().atZone(ZoneOffset.UTC).minusYears(2).toInstant();
        UUID churchId = church("lisboa", null);
        Church church = churchRepository.findById(churchId).orElseThrow();
        UUID tooOld = consent(church, twoYearsAgo.minus(Duration.ofDays(1)));
        UUID justKept = consent(church, twoYearsAgo.plus(Duration.ofDays(1)));
        UUID current = consent(church, null);

        HousekeepingResult result = housekeepingService.run();

        assertThat(result.consentsDeleted()).isEqualTo(1);
        assertThat(consentRepository.findAllById(List.of(tooOld, justKept, current)))
                .extracting(Consent::getId)
                .containsExactlyInAnyOrder(justKept, current);
    }

    @Test
    void aPurgedChurchsConsentsWaitTheirTwoYears() {
        UUID churchId = church("braga", clock.instant().minus(Duration.ofDays(91)));
        UUID kept = consent(churchRepository.findById(churchId).orElseThrow(), null);

        HousekeepingResult result = housekeepingService.run();

        assertThat(result.churchesPurged()).isEqualTo(1);
        assertThat(result.consentsDeleted()).isZero();
        entityManager.clear();
        assertThat(consentRepository.findById(kept).orElseThrow().getChurchName()).isEqualTo("Church in braga");
    }

    @Test
    void sweepsThePhotosToo() {
        imageRepository.saveAndFlush(new Image("churches/lost.webp", Image.WEBP, 40, 30, 640, null, clock.instant()));

        assertThat(housekeepingService.run().photosWithoutFile()).isEqualTo(1);
    }

    @Test
    void writesNoActivityLineOfItsOwn() {
        housekeepingService.run();

        assertThat(activityLogRepository.count()).isZero();
    }

    // trashedAt null keeps it out of the trash
    private UUID church(String slug, Instant trashedAt) {
        UUID userId = TestUsers.save(userRepository, clock, Role.EDITOR).getId();
        Church church = new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, "PT"), slug,
                null, clock.instant().minus(Duration.ofDays(200)));
        church.getTranslations().add(new ChurchTranslation(church, entityManager.getReference(Language.class, "en"),
                "Church in " + slug, null, null));
        if (trashedAt != null) {
            church.moveToTrash(userId, trashedAt);
        }
        return churchRepository.saveAndFlush(church).getId();
    }

    private UUID event(String slug, Instant trashedAt) {
        UUID userId = TestUsers.save(userRepository, clock, Role.EDITOR).getId();
        Event event = new Event(slug, LocalDate.of(2026, 1, 1), null, clock.instant().minus(Duration.ofDays(200)));
        event.setOwnPlace(entityManager.getReference(Country.class, "ES"), "Madrid", null, null);
        if (trashedAt != null) {
            event.moveToTrash(userId, trashedAt);
        }
        return eventRepository.saveAndFlush(event).getId();
    }

    // endedAt null: the church's current consent
    private UUID consent(Church church, Instant endedAt) {
        UUID userId = TestUsers.save(userRepository, clock, Role.EDITOR).getId();
        Consent consent = Consent.forChurchContact(church, LocalDate.of(2024, 1, 1), "Signed form", userId,
                clock.instant().minus(Duration.ofDays(1000)));
        if (endedAt != null) {
            consent.end(endedAt);
        }
        return consentRepository.saveAndFlush(consent).getId();
    }

    private Long line(Instant occurredAt) {
        return activityLogRepository
                .saveAndFlush(ActivityLog.loginRejected("old@example.com", LoginRejectionReason.NOT_REGISTERED, occurredAt))
                .getId();
    }

    // A session row as Spring Session writes it, plus one attribute; returns its primary_id
    private String session(long expiryTime) {
        String primaryId = UUID.randomUUID().toString();
        jdbcClient.sql("""
                        INSERT INTO spring_session (primary_id, session_id, creation_time, last_access_time,
                                                    max_inactive_interval, expiry_time)
                        VALUES (:primaryId, :sessionId, 0, 0, 1800, :expiry)""")
                .param("primaryId", primaryId)
                .param("sessionId", UUID.randomUUID().toString())
                .param("expiry", expiryTime)
                .update();
        jdbcClient.sql("""
                        INSERT INTO spring_session_attributes (session_primary_id, attribute_name, attribute_bytes)
                        VALUES (:primaryId, 'test', '\\x00')""")
                .param("primaryId", primaryId)
                .update();
        return primaryId;
    }
}
