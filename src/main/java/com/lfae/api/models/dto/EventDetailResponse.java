package com.lfae.api.models.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.lfae.api.models.entities.RegistrationStatus;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * One event's page (GET /api/events/{slug}): the fields of {@link EventSummaryResponse}, plus its
 * description. They are repeated instead of nesting the summary, so the JSON stays flat.
 *
 * @param description its paragraphs, empty when there is none
 */
public record EventDetailResponse(
        String slug,
        String title,
        String summary,
        LocalDate startDate,
        LocalDate endDate,
        @JsonFormat(pattern = "HH:mm")
        LocalTime startTime,
        @JsonFormat(pattern = "HH:mm")
        LocalTime endTime,
        EventPlaceResponse place,
        RegistrationStatus registration,
        String registrationUrl,
        ImageResponse cover,
        List<String> description
) {
}
