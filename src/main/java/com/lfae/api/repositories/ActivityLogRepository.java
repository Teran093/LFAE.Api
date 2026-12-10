package com.lfae.api.repositories;

import com.lfae.api.models.entities.ActivityLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Writes activity log lines and reads them for the Activity page. JpaSpecificationExecutor lets
 * ActivityLogService build the WHERE from whichever filters were sent.
 */
public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long>, JpaSpecificationExecutor<ActivityLog> {
}
