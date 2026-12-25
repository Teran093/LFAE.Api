package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ChurchType;

import java.math.BigDecimal;
import java.util.List;

/**
 * One church's page (GET /api/churches/{slug}): the same fields as the list, plus its description,
 * contact and gallery. The fields are repeated instead of nesting the summary, so the JSON stays flat.
 *
 * @param description its paragraphs, empty when there is none
 * @param contact     null when the church has no contact of its own (the website shows the ministry's)
 * @param gallery     in the order chosen in the dashboard
 */
public record ChurchDetailResponse(
        String slug,
        ChurchType type,
        String name,
        String city,
        CountryResponse country,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        List<MeetingResponse> meetings,
        ImageResponse cover,
        List<String> description,
        ChurchContactResponse contact,
        List<ImageResponse> gallery
) {
}
