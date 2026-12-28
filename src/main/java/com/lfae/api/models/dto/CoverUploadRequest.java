package com.lfae.api.models.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * What comes with an event's cover, in the same request as the file. As ImageUploadRequest, without
 * the kind: events have no gallery.
 *
 * @param translations one entry per language; the default language must have an alt text
 * @param framing      which part stays in view; null for the middle
 */
public record CoverUploadRequest(
        @NotNull
        List<@NotNull @Valid ImageTranslationRequest> translations,
        @Valid
        ImageFramingDto framing) {
}
