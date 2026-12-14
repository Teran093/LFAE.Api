package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ChurchType;

import java.math.BigDecimal;
import java.util.List;

/**
 * A church in the website's list (GET /api/churches), with its texts in the requested language.
 * latitude and longitude are both null when the church has no map position; cover is null when it
 * has no cover photo (the website shows a generic one).
 */
public record ChurchSummaryResponse(
        String slug,
        ChurchType type,
        String name,
        String city,
        CountryResponse country,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        List<MeetingResponse> meetings,
        ImageResponse cover
) {
}
