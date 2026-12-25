package com.lfae.api.models.dto;

import java.time.Instant;
import java.time.LocalDate;

/**
 * The consent that allows publishing some data, for the dashboard only.
 *
 * @param givenAt    the day the person gave it
 * @param note       null for contributors: it can say where a signed paper is kept
 * @param recordedAt when it was saved in the dashboard
 */
public record ConsentResponse(
        LocalDate givenAt,
        String note,
        Instant recordedAt) {
}
