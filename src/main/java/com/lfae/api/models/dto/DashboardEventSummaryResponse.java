package com.lfae.api.models.dto;

import com.lfae.api.models.entities.RegistrationStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * An event in the dashboard's list (GET /api/dashboard/events?lang=es), its texts in the dashboard's
 * language or in the default one.
 *
 * @param over     its last day has passed: published or not, it isn't on the website
 * @param churchId the church where it takes place; null for a place of its own. When a church can't go to the
 *                 trash (409 CHURCH_HAS_EVENTS), the dashboard lists its events that aren't over with it
 * @param church   the name of the church where it takes place; null for a place of its own
 * @param city     of the church or of its own place
 */
public record DashboardEventSummaryResponse(
        UUID id,
        String slug,
        String title,
        boolean published,
        boolean over,
        LocalDate startDate,
        LocalDate endDate,
        UUID churchId,
        String church,
        String city,
        CountryResponse country,
        RegistrationStatus registration,
        Instant updatedAt) {
}
