package com.lfae.api.models.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/**
 * The days of the new event when duplicating one; everything else comes from the original.
 *
 * @param endDate the last day; null, or the same as startDate, for a one-day event
 */
public record DuplicateEventRequest(
        @NotNull
        LocalDate startDate,
        LocalDate endDate) {

    /** Checked by @Valid, as in EventRequest. */
    @AssertTrue(message = "the end can't come before the start")
    public boolean isInOrder() {
        // Without a start date, its own @NotNull already says so
        return startDate == null || endDate == null || !endDate.isBefore(startDate);
    }
}
