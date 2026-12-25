package com.lfae.api.models.dto;

/** A country's name in one language, as stored. */
public record CountryTranslationResponse(
        String languageCode,
        String name) {
}
