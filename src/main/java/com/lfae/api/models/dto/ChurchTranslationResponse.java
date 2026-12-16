package com.lfae.api.models.dto;

/**
 * A church's texts in one language, as stored, for the dashboard form. Unlike the website's answer
 * there is no fallback: a text that was never written is null.
 *
 * @param description the whole text, paragraphs split by a blank line (the website gets them as a list)
 */
public record ChurchTranslationResponse(
        String languageCode,
        String name,
        String city,
        String description) {
}
