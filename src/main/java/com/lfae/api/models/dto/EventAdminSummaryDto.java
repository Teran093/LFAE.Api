package com.lfae.api.models.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * One row of the dashboard's events list.
 *
 * @param name      in the default language (or any language if that translation is missing)
 * @param languages codes of the languages the event is translated into
 */
public record EventAdminSummaryDto(
        UUID id,
        String name,
        LocalDateTime startDate,
        LocalDateTime endDate,
        String timeZone,
        boolean active,
        List<String> languages,
        List<String> missingLanguages
) {
}
