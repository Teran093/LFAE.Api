package com.lfae.api.models.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * What can change in a photo already uploaded: its texts and, on a cover, its framing. Another file is
 * another photo.
 *
 * @param translations the whole list, so a language left out is deleted; the default language must have
 *                     an alt text
 * @param framing      null leaves the stored one as it is
 */
public record ImageUpdateRequest(
        @NotNull
        List<@NotNull @Valid ImageTranslationRequest> translations,
        @Valid
        ImageFramingDto framing) {
}
