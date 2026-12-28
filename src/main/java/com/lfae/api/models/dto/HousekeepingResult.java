package com.lfae.api.models.dto;

/**
 * What the weekly housekeeping deleted, and how many photos lost their file. Only counts: the Action
 * that calls it prints them in a public log.
 */
public record HousekeepingResult(
        int activityLinesDeleted,
        int sessionsDeleted,
        int eventsPurged,
        int churchesPurged,
        int consentsDeleted,
        int orphanFilesDeleted,
        int photosWithoutFile) {
}
