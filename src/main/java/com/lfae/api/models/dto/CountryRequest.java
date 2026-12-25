package com.lfae.api.models.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;
import java.util.Locale;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * A country as the dashboard adds it. The service checks what needs more than the format: a real ISO
 * code, not added yet, the default language's name, no name taken by another country.
 *
 * @param code         ISO 3166-1 alpha-2, in any case ("be" is read as "BE")
 * @param translations one entry per language; the default language must have a name
 */
public record CountryRequest(
        @NotBlank
        @Pattern(regexp = "^[A-Z]{2}$")
        String code,
        @NotNull
        List<@NotNull @Valid CountryTranslationRequest> translations) {

    // Runs before validation, so @Pattern checks the uppercase code
    public CountryRequest {
        code = trimToNull(code);
        if (code != null) {
            code = code.toUpperCase(Locale.ROOT);
        }
    }
}
