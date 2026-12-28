package com.lfae.api.models.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.lfae.api.models.entities.RegistrationStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * One event as the dashboard's form edits it: the same fields as {@link EventRequest}, plus its id,
 * dates and whether it's published, so the form can be filled and sent back as it is.
 *
 * @param translations only the languages that have some text, the default one first
 * @param cover        null when it has none; changed through its own endpoints, not with the form
 * @param version      to send back when saving, so another person's changes are never overwritten
 */
public record DashboardEventResponse(
        UUID id,
        boolean published,
        String slug,
        LocalDate startDate,
        LocalDate endDate,
        @JsonFormat(pattern = "HH:mm")
        LocalTime startTime,
        @JsonFormat(pattern = "HH:mm")
        LocalTime endTime,
        UUID churchId,
        EventPlaceDto place,
        RegistrationStatus registration,
        String registrationUrl,
        List<EventTranslationDto> translations,
        DashboardImageResponse cover,
        Instant createdAt,
        Instant updatedAt,
        int version) {
}
