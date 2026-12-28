package com.lfae.api.models.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * An event in the trash (GET /api/dashboard/events/trash?lang=es), for the owners' Trash tab.
 *
 * @param endDate       null for a one-day event
 * @param deletedByName who moved it there, as their name reads today
 * @param purgeAt       when the weekly housekeeping deletes it for good: see {@link TrashedChurchResponse}
 */
public record TrashedEventResponse(
        UUID id,
        String slug,
        String title,
        LocalDate startDate,
        LocalDate endDate,
        Instant deletedAt,
        String deletedByName,
        Instant purgeAt) {
}
