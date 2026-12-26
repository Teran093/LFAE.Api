package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ChurchType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One church as the dashboard form edits it (GET /api/dashboard/churches/{id}): the same fields
 * as ChurchRequest, plus its id, photos and dates, so the form can be filled and sent back as it is.
 *
 * @param translations only the languages that have some text, English first
 * @param contact      null when the church has none
 * @param meetings     Monday first, then by time
 * @param cover        null when the church has none
 * @param gallery      in the order chosen in the dashboard
 * @param version      to send back when saving, so another person's changes are never overwritten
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
        DashboardImageResponse cover,
        List<DashboardImageResponse> gallery,
        Instant createdAt,
        Instant updatedAt,
        int version) {
}
