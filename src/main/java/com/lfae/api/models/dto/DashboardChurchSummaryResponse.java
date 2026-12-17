package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ChurchType;

import java.time.Instant;
import java.util.UUID;

/**
 * A church in the dashboard's list (GET /api/dashboard/churches?lang=es). Name and country come in
 * the dashboard's language, falling back to the default one.
 *
 * @param city          the local name, as stored and edited ("Lisboa")
 * @param localizedCity the city in the dashboard's language ("Lisbon"); null when there is none or it
 *                      reads the same, so the dashboard shows "Lisboa / Lisbon" or just "Lisboa"
 */
public record DashboardChurchSummaryResponse(
        UUID id,
        String slug,
        ChurchType type,
        String name,
        String city,
        String localizedCity,
        CountryResponse country,
        Instant updatedAt) {
}
