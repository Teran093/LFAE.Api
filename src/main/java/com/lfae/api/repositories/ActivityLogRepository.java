package com.lfae.api.repositories;

import com.lfae.api.models.entities.ActivityLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

/**
 * Writes activity log lines and reads them for the Activity page. JpaSpecificationExecutor lets
 * ActivityLogService build the WHERE from whichever filters were sent.
 */
public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long>, JpaSpecificationExecutor<ActivityLog> {
    /** Deletes the lines older than cutoff in one statement, for the weekly housekeeping; how many. */
    @Modifying
    @Query("delete from ActivityLog line where line.occurredAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
