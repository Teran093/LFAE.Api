package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ImageKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * What comes with an uploaded photo, in the same request as the file, so a photo never exists
 * without its alt text.
 *
 * @param kind         "cover" replaces the church's cover; "gallery" adds the photo at the end
 * @param translations one entry per language; the default language must have an alt text
 * @param framing      which part of a cover stays in view; null for the middle, and for a gallery photo
 */
public record ImageUploadRequest(
        @NotNull
        ImageKind kind,
        @NotNull
        List<@NotNull @Valid ImageTranslationRequest> translations,
        @Valid
        ImageFramingDto framing) {
}
