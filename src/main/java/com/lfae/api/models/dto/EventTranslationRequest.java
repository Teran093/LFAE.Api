package com.lfae.api.models.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Texts of an event in one language, as sent and received by the dashboard. */
public record EventTranslationRequest(
        @NotBlank @Size(max = 255)
        String name,
        @Size(max = 5000)
        String description
) {
}
