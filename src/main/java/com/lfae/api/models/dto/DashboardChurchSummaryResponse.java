package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ChurchType;

import java.time.Instant;
import java.util.UUID;

/**
 * A church in the dashboard's list (GET /api/dashboard/churches). The dashboard is in English, so
 * name and country are the English ones; city is the local name, as stored.
 */
public record DashboardChurchSummaryResponse(
        UUID id,
        String slug,
        ChurchType type,
        String name,
        String city,
        CountryResponse country,
        Instant updatedAt) {
}
