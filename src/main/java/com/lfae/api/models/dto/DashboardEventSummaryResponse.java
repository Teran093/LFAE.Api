package com.lfae.api.models.dto;

import com.lfae.api.models.entities.RegistrationStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * An event in the dashboard's list (GET /api/dashboard/events?lang=es), its texts in the dashboard's
 * language or in the default one.
 *
 * @param over    its last day has passed: published or not, it isn't on the website
 * @param church  the name of the church where it takes place; null for a place of its own
 * @param city    of the church or of its own place
 */
public record DashboardEventSummaryResponse(
        UUID id,
        String slug,
        String title,
        boolean published,
        boolean over,
        LocalDate startDate,
        LocalDate endDate,
        String church,
        String city,
        CountryResponse country,
        RegistrationStatus registration,
        Instant updatedAt) {
}
