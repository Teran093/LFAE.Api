package com.lfae.api.models.dto;

/** What the weekly housekeeping deleted. Later modules add their own counts (trash, R2 files). */
public record HousekeepingResult(int activityLinesDeleted, int sessionsDeleted) {
}
