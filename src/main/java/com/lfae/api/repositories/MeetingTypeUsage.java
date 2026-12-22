package com.lfae.api.repositories;

import java.util.UUID;

/** How many churches have a meeting of one type, read for the whole catalog in one query. */
public record MeetingTypeUsage(UUID meetingTypeId, Long churchCount) {
}
