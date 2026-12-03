package com.lfae.api.repositories;

import com.lfae.api.models.entities.ActivityLog;
import org.springframework.data.jpa.repository.JpaRepository;

/** Writes activity log lines; the queries for the Activity page come with the dashboard endpoints. */
public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
}
