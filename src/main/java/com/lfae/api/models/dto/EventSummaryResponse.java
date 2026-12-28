package com.lfae.api.models.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.lfae.api.models.entities.RegistrationStatus;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * An event in the website's list (GET /api/events), with its texts in the requested language.
 *
 * @param endDate         the last day; null for a one-day event
 * @param startTime       on the first day, local to the place; null when it isn't known
 * @param endTime         on the last day
 * @param registrationUrl the form, only while registration is open
 * @param cover           null when it has no photo (the website shows a generic one)
 */
public record EventSummaryResponse(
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
        ImageResponse cover
) {
}
