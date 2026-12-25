package com.lfae.api.models.dto;

/** A photo's texts in one language, as stored. */
public record ImageTranslationResponse(
        String languageCode,
        String altText,
        String caption) {
}
