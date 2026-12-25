package com.lfae.api.models.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * A photo's texts, as the dashboard saves them: the whole list, so a language left out is deleted.
 *
 * @param translations one entry per language; the default language must have an alt text
 */
public record ImageTextsRequest(
        @NotNull
        List<@NotNull @Valid ImageTranslationRequest> translations) {
}
