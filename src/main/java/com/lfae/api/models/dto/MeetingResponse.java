package com.lfae.api.models.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;

/**
 * A weekly meeting as the website shows it. weekday is lowercase ("sunday"), like the client's
 * Weekday type; startTime is the church's local time.
 */
public record MeetingResponse(
        String type,
        String weekday,
        // "10:30" instead of Jackson's default "10:30:00"
        @JsonFormat(pattern = "HH:mm")
        LocalTime startTime
) {
}
