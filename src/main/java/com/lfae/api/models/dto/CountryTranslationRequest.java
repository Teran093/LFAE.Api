package com.lfae.api.models.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import static com.lfae.api.utils.Texts.trimToNull;

/** A country's name in one language. A language left empty is skipped when saving. */
public record CountryTranslationRequest(
        @NotBlank
        @Pattern(regexp = "^[a-z]{2}$")
        String languageCode,
        @Size(max = 100)
        String name) {

    // Runs before validation, so @Size counts the trimmed text
    public CountryTranslationRequest {
        languageCode = trimToNull(languageCode);
        name = trimToNull(name);
    }
}
