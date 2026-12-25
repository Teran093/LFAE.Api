package com.lfae.api.models.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * A meeting type as the dashboard creates or edits it: only its names. The service checks the rules
 * that need the database (the default language's name, no name taken by another type).
 *
 * @param translations one entry per language; the default language must have a name
 */
public record MeetingTypeRequest(
        @NotNull
        List<@NotNull @Valid MeetingTypeTranslationRequest> translations) {
}
