package com.lfae.api.services;

import com.lfae.api.models.dto.HousekeepingResult;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.LoginRejectionReason;
import com.lfae.api.repositories.ActivityLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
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

        assertThat(housekeepingService.run()).isEqualTo(new HousekeepingResult(0, 0));
    }

    @Test
    void writesNoActivityLineOfItsOwn() {
        housekeepingService.run();

        assertThat(activityLogRepository.count()).isZero();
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
