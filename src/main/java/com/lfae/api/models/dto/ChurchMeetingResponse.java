package com.lfae.api.models.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;
import java.util.UUID;

/**
 * A weekly meeting as the church form receives it: the same fields it sends back. The type's name
 * comes from the catalog the form already has.
 */
public record ChurchMeetingResponse(
        UUID meetingTypeId,
        String weekday,
        @JsonFormat(pattern = "HH:mm")
        LocalTime startTime) {
}
