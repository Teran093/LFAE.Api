package com.lfae.api.services;

import com.lfae.api.models.dto.HousekeepingResult;
import com.lfae.api.repositories.ActivityLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

/**
 * The weekly clean-up, called from outside (a GitHub Action) because Cloud Run stops the API when
 * idle, so a timer inside it wouldn't run. Deletes rows nobody needs; safe to run twice. It writes
 * no activity_log line: one every week would say nothing.
 */
@Service
public class HousekeepingService {
    private static final Logger log = LoggerFactory.getLogger(HousekeepingService.class);

    private final ActivityLogRepository activityLogRepository;
    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public HousekeepingService(
            ActivityLogRepository activityLogRepository,
            JdbcClient jdbcClient,
            TransactionTemplate transactionTemplate,
            Clock clock
    ) {
        this.activityLogRepository = activityLogRepository;
        this.jdbcClient = jdbcClient;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    /**
     * Runs every job, each in its own transaction, so one failing keeps what the others deleted.
     * If any failed, throws once all have run: a 500, so the weekly Action shows as failed.
     */
    public HousekeepingResult run() {
        Instant now = clock.instant();
        List<String> failed = new ArrayList<>();

        // Two calendar years back, in UTC
        Instant cutoff = now.atZone(ZoneOffset.UTC).minusYears(2).toInstant();
        int activityLines = runJob("activity log", failed, () -> activityLogRepository.deleteOlderThan(cutoff));

        // Spring Session's own table, so plain SQL; its attributes go with it (ON DELETE CASCADE).
        // expiry_time is in milliseconds. These sessions are already refused when read
        int sessions = runJob("expired sessions", failed, () -> jdbcClient
                .sql("DELETE FROM spring_session WHERE expiry_time < :now")
                .param("now", now.toEpochMilli())
                .update());

        if (!failed.isEmpty()) {
            throw new IllegalStateException("Housekeeping jobs failed: " + failed);
        }
        log.info("Housekeeping deleted {} activity lines and {} expired sessions", activityLines, sessions);
        return new HousekeepingResult(activityLines, sessions);
    }

    private int runJob(String name, List<String> failed, IntSupplier job) {
        try {
            Integer deleted = transactionTemplate.execute(status -> job.getAsInt());
            return deleted == null ? 0 : deleted;
        } catch (RuntimeException e) {
            log.error("Housekeeping job '{}' failed", name, e);
            failed.add(name);
            return 0;
        }
    }
}
