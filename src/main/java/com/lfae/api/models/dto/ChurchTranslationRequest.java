package com.lfae.api.models.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * A church's texts in one language, as the dashboard form sends them. Every text is optional:
 * an empty one is sent as null, and a language with no text at all is skipped when saving.
 *
 * @param city        only where the name changes ("Lisbon" for "Lisboa")
 * @param description paragraphs split by a blank line
 */
public record ChurchTranslationRequest(
        @NotBlank
        @Pattern(regexp = "^[a-z]{2}$")
        String languageCode,
        @Size(max = 150)
        String name,
        @Size(max = 100)
        String city,
        @Size(max = 4000)
        String description) {

    // Runs before validation: an empty field in the form becomes null, and @Size counts the trimmed text
    public ChurchTranslationRequest {
        languageCode = trimToNull(languageCode);
        name = trimToNull(name);
        city = trimToNull(city);
        description = trimToNull(description);
    }

    /** True when the form left every text of this language empty. */
    public boolean isEmpty() {
        return name == null && city == null && description == null;
    }
}
