package com.lfae.api.models.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Public read model of an event, with its texts in one language.
 *
 * @param contentLanguage language of name and description; it can differ from the requested one
 *                        when the event isn't translated (the client marks it with a lang attribute)
 * @param countryName     in contentLanguage, like name and description
 * @param startDate       in the event's own time zone, so the client shows the local time as is
 */
public record EventDto(
        UUID id,
        String contentLanguage,
        String name,
        String description,
        String countryCode,
        String countryName,
        String city,
        String address,
        OffsetDateTime startDate,
        OffsetDateTime endDate,
        String timeZone
) {
}
