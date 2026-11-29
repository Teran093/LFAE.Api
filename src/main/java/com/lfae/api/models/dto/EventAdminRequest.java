package com.lfae.api.models.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Body to create or replace an event from the dashboard.
 *
 * @param startDate    wall-clock time in {@code timeZone}, as the organizer writes it ("2027-07-10T20:00")
 * @param timeZone     IANA zone, e.g. "Europe/Madrid"
 * @param translations by language code ("en", "es"…); the default language is required. Languages
 *                     left out are deleted on update
 */
public record EventAdminRequest(
        @NotNull
        LocalDateTime startDate,
        LocalDateTime endDate,
        @NotBlank @Size(max = 50)
        String timeZone,
        @NotNull
        Boolean active,
        String countryCode,
        @Size(max = 100)
        String city,
        @Size(max = 255)
        String address,
        @NotNull
        Map<String, @NotNull @Valid EventTranslationRequest> translations
) {
}
