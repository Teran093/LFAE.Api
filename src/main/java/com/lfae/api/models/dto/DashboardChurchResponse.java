package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ChurchType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One church as the dashboard form edits it (GET /api/dashboard/churches/{id}): the same fields
 * as ChurchRequest, plus its id and dates, so the form can be filled and sent back as it is.
 * Images come with their own part.
 *
 * @param translations only the languages that have some text, English first
 * @param contact      null when the church has none
 * @param meetings     Monday first, then by time
 */
public record DashboardChurchResponse(
        UUID id,
        ChurchType type,
        String slug,
        String countryCode,
        String city,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        List<ChurchTranslationResponse> translations,
        DashboardChurchContactResponse contact,
        List<ChurchMeetingResponse> meetings,
        Instant createdAt,
        Instant updatedAt) {
}
