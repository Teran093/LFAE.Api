package com.lfae.api.models.dto;

/** Read model: the name is resolved from country_translations for the requested display language. */
public record CountryDto(
        String code,
        String name
) {
}
