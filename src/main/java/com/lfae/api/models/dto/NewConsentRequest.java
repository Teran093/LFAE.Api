package com.lfae.api.models.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * A person's permission to publish their data, as the form records it. The service refuses a date
 * in the future (it needs the Clock).
 *
 * @param givenAt the day the person gave it ("2026-12-20"), not the day it's typed in
 * @param note    how it was given or where the proof is kept: without it, it proves nothing
 */
public record NewConsentRequest(
        @NotNull
        LocalDate givenAt,
        @NotBlank
        @Size(max = 500)
        String note) {

    // Runs before validation, so @Size counts the trimmed text
    public NewConsentRequest {
        note = trimToNull(note);
    }
}
