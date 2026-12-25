package com.lfae.api.models.dto;

/** A country with its name in the requested language ("Portugal", "Alemania"). */
public record CountryResponse(
        String code,
        String name
) {
}
