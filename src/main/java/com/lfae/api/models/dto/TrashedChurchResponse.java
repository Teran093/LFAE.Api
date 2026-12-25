package com.lfae.api.models.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * A church in the trash (GET /api/dashboard/churches/trash?lang=es), for the owners' Trash tab.
 *
 * @param deletedByName who moved it there, as their name reads today
 * @param purgeAt       when the weekly housekeeping deletes it for good, if nobody restores it first;
 *                      the dashboard counts the days left itself, so an open page never shows a stale number
 */
public record TrashedChurchResponse(
        UUID id,
        String slug,
        String name,
        String city,
        CountryResponse country,
        Instant deletedAt,
        String deletedByName,
        Instant purgeAt) {
}
