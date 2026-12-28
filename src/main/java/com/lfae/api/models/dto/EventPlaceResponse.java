package com.lfae.api.models.dto;

import java.math.BigDecimal;

/**
 * Where an event takes place, the same shape for a church and for a place of its own.
 *
 * @param church  the church to link to; null for a place of its own
 * @param venue   the name of a place of its own ("Hotel Example"); null at a church
 * @param address null when it isn't known, like latitude and longitude
 */
public record EventPlaceResponse(
        ChurchLink church,
        String venue,
        String address,
        String city,
        CountryResponse country,
        BigDecimal latitude,
        BigDecimal longitude
) {
    /** What a link to the church's page needs. */
    public record ChurchLink(String slug, String name) {
    }
}
