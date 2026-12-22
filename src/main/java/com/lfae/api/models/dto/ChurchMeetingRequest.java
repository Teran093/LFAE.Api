package com.lfae.api.models.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Locale;
import java.util.UUID;

/**
 * A weekly meeting in the church form.
 *
 * @param weekday   lowercase, as the website answers it: "sunday"
 * @param startTime the church's local time, "10:30"; seconds are refused
 */
public record ChurchMeetingRequest(
        @NotNull
        UUID meetingTypeId,
        @NotBlank
        @Pattern(regexp = "^(monday|tuesday|wednesday|thursday|friday|saturday|sunday)$")
        String weekday,
        @NotNull
        @JsonFormat(pattern = "HH:mm")
        LocalTime startTime) {

    /** The weekday as Java's DayOfWeek. Call it only after @Valid has checked the text. */
    public DayOfWeek toDayOfWeek() {
        return DayOfWeek.valueOf(weekday.toUpperCase(Locale.ROOT));
    }
}
