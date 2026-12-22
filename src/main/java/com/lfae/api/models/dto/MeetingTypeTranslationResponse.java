package com.lfae.api.models.dto;

/** A meeting type's name in one language, as stored. */
public record MeetingTypeTranslationResponse(
        String languageCode,
        String name) {
}
