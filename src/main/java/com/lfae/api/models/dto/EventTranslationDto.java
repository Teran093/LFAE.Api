package com.lfae.api.models.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * An event's texts in one language, as the dashboard's form reads and sends them. Every text is
 * optional and null when empty; a language with no text at all is skipped when saving.
 *
 * @param summary     one or two sentences, for the lists
 * @param description paragraphs split by a blank line
 * @param city        only for a place of its own, and only where the name changes ("Lisbon")
 */
public record EventTranslationDto(
        @NotBlank
        @Pattern(regexp = "^[a-z]{2}$")
        String languageCode,
        @Size(max = 150)
        String title,
        @Size(max = 300)
        String summary,
        @Size(max = 4000)
        String description,
        @Size(max = 100)
        String city) {

    // Runs before validation: an empty field becomes null, and @Size counts the trimmed text
    public EventTranslationDto {
        languageCode = trimToNull(languageCode);
        title = trimToNull(title);
        summary = trimToNull(summary);
        description = trimToNull(description);
        city = trimToNull(city);
    }

    public EventTranslationDto withoutCity() {
        return new EventTranslationDto(languageCode, title, summary, description, null);
    }

    /** True when the form left every text of this language empty. Not part of the answer. */
    @JsonIgnore
    public boolean isEmpty() {
        return title == null && summary == null && description == null && city == null;
    }
}
