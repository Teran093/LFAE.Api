package com.lfae.api.models.dto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * An event with every translation, for the dashboard's edit form. Dates are wall-clock times in
 * {@code timeZone}, the same shape as {@link EventAdminRequest}.
 *
 * @param missingLanguages active languages that have no translation yet
 */
public record EventAdminDto(
        UUID id,
        Instant creationDate,
        LocalDateTime startDate,
        LocalDateTime endDate,
        String timeZone,
        boolean active,
        String countryCode,
        String city,
        String address,
        Map<String, EventTranslationRequest> translations,
        List<String> missingLanguages
) {
}
