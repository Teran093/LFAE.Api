package com.lfae.api.models.dto;

/** What the weekly housekeeping deleted. Later modules add their own counts (R2 files, events). */
public record HousekeepingResult(
        int activityLinesDeleted,
        int sessionsDeleted,
        int churchesPurged,
        int consentsDeleted) {
}
