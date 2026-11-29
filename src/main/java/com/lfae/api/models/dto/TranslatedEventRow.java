package com.lfae.api.models.dto;

import java.time.Instant;
import java.util.UUID;

/** Raw result of the translated events query; EventService turns it into an {@link EventDto}. */
public record TranslatedEventRow(
        UUID id,
        String contentLanguage,
        String name,
        String description,
        String countryCode,
        String countryName,
        String city,
        String address,
        Instant startDate,
        Instant endDate,
        String timeZone
) {
}
