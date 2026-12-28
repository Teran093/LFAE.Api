package com.lfae.api.services;

import com.lfae.api.models.dto.HousekeepingResult;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.Event;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ConsentRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.utils.Trash;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The weekly clean-up, called from outside (a GitHub Action) because Cloud Run stops the API when
 * idle, so a timer inside it wouldn't run. Deletes rows nobody needs; safe to run twice. It writes
 * no activity_log line of its own (one every week would say nothing), only a PURGE line per event
 * or church it deletes for good.
 */
@Service
public class HousekeepingService {
    private static final Logger log = LoggerFactory.getLogger(HousekeepingService.class);

    private final ActivityLogRepository activityLogRepository;
    private final ChurchRepository churchRepository;
    private final ConsentRepository consentRepository;
    private final EventRepository eventRepository;
    private final ChurchTrashService churchTrashService;
    private final EventTrashService eventTrashService;
    private final ImageSweepService imageSweepService;
    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final Period keepConsentsFor;

    public HousekeepingService(
            ActivityLogRepository activityLogRepository,
            ChurchRepository churchRepository,
            ConsentRepository consentRepository,
            EventRepository eventRepository,
            ChurchTrashService churchTrashService,
            EventTrashService eventTrashService,
            ImageSweepService imageSweepService,
            JdbcClient jdbcClient,
            TransactionTemplate transactionTemplate,
            Clock clock,
            @Value("${lfae.consents.keep-for}") Period keepConsentsFor
    ) {
        this.activityLogRepository = activityLogRepository;
        this.churchRepository = churchRepository;
        this.consentRepository = consentRepository;
        this.eventRepository = eventRepository;
        this.churchTrashService = churchTrashService;
        this.eventTrashService = eventTrashService;
        this.imageSweepService = imageSweepService;
        this.jdbcClient = jdbcClient;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
        this.keepConsentsFor = keepConsentsFor;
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
        int activityLines = runJob("activity log", failed, 0, () -> activityLogRepository.deleteOlderThan(cutoff));

        // Spring Session's own table, so plain SQL; its attributes go with it (ON DELETE CASCADE).
        // expiry_time is in milliseconds. These sessions are already refused when read
        int sessions = runJob("expired sessions", failed, 0, () -> jdbcClient
                .sql("DELETE FROM spring_session WHERE expiry_time < :now")
                .param("now", now.toEpochMilli())
                .update());

        Instant trashCutoff = now.minus(Trash.TIME_IN_TRASH);
        // Before the churches, which would first copy their place to these events
        int events = runJob("trashed events", failed, 0, () -> purgeEventsTrashedBefore(trashCutoff));

        // Before the consents: a purged church's consents end now, so they're never deleted in the same run
        int churches = runJob("trashed churches", failed, 0, () -> purgeChurchesTrashedBefore(trashCutoff));

        Instant consentCutoff = now.atZone(ZoneOffset.UTC).minus(keepConsentsFor).toInstant();
        int consents = runJob("ended consents", failed, 0, () -> consentRepository.deleteEndedBefore(consentCutoff));

        // After the events and churches, whose photos leave with them: a file that couldn't be deleted has no row now
        ImageSweepService.Result photos = runJob("photo files", failed, new ImageSweepService.Result(0, 0),
                imageSweepService::sweep);

        if (!failed.isEmpty()) {
            throw new IllegalStateException("Housekeeping jobs failed: " + failed);
        }
        log.info("Housekeeping deleted {} activity lines, {} expired sessions, {} trashed events, {} trashed churches, {} ended consents and {} orphan files",
                activityLines, sessions, events, churches, consents, photos.orphansDeleted());
        return new HousekeepingResult(activityLines, sessions, events, churches, consents,
                photos.orphansDeleted(), photos.rowsWithoutFile());
    }

    private int purgeEventsTrashedBefore(Instant cutoff) {
        List<Event> events = eventRepository.findByDeletedAtBefore(cutoff);
        for (Event event : events) {
            eventTrashService.purge(null, event);
        }
        return events.size();
    }

    // One PURGE line each, with no user: nobody in the dashboard did it
    private int purgeChurchesTrashedBefore(Instant cutoff) {
        List<Church> churches = churchRepository.findByDeletedAtBefore(cutoff);
        for (Church church : churches) {
            churchTrashService.purge(null, church);
        }
        return churches.size();
    }

    private <T> T runJob(String name, List<String> failed, T ifItFails, Supplier<T> job) {
        try {
            return transactionTemplate.execute(status -> job.get());
        } catch (RuntimeException e) {
            log.error("Housekeeping job '{}' failed", name, e);
            failed.add(name);
            return ifItFails;
        }
    }
}
