package com.lfae.api.models.dto;

/**
 * A free slug for the church form (GET /api/dashboard/churches/slug-suggestion).
 *
 * @param slug null when neither the city nor the name gives a usable one
 */
public record SlugSuggestionResponse(String slug) {
}
