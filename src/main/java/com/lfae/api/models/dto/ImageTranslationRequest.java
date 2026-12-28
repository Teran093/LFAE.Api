package com.lfae.api.models.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * A photo's texts in one language. A language with both texts empty is skipped when saving.
 *
 * @param altText describes the scene for people who can't see it; never names people
 * @param caption shown over the bottom of a gallery photo; a cover has none
 */
public record ImageTranslationRequest(
        @NotBlank
        @Pattern(regexp = "^[a-z]{2}$")
        String languageCode,
        @Size(max = 250)
        String altText,
        @Size(max = 150)
        String caption) {

    // Runs before validation, so @Size counts the trimmed text
    public ImageTranslationRequest {
        languageCode = trimToNull(languageCode);
        altText = trimToNull(altText);
        caption = trimToNull(caption);
    }

    /** True when the form left both texts of this language empty. */
    public boolean isEmpty() {
        return altText == null && caption == null;
    }
}
