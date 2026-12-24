package com.lfae.api.models.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * A country's names as the dashboard edits them. The code isn't here: it never changes, because
 * churches point to it.
 *
 * @param translations one entry per language; the default language must have a name
 */
public record CountryNamesRequest(
        @NotNull
        List<@NotNull @Valid CountryTranslationRequest> translations) {
}
