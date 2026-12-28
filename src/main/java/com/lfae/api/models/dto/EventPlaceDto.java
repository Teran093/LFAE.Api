package com.lfae.api.models.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Locale;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * An event's own place (a rented hall), as the dashboard's form reads and sends it.
 *
 * @param venue       its name ("Hotel Example"); optional, like the address and the coordinates
 * @param city        the local name ("Lisboa"); its translations go with the event's texts
 * @param countryCode "PT"; lowercase is accepted and turned to uppercase
 */
public record EventPlaceDto(
        @Size(max = 150)
        String venue,
        @Size(max = 255)
        String address,
        @NotBlank
        @Size(max = 100)
        String city,
        @NotBlank
        @Pattern(regexp = "^[A-Z]{2}$")
        String countryCode,
        @DecimalMin("-90")
        @DecimalMax("90")
        @Digits(integer = 2, fraction = 6)
        BigDecimal latitude,
        @DecimalMin("-180")
        @DecimalMax("180")
        @Digits(integer = 3, fraction = 6)
        BigDecimal longitude) {

    // Runs before validation, so the checks see the cleaned values
    public EventPlaceDto {
        venue = trimToNull(venue);
        address = trimToNull(address);
        city = trimToNull(city);
        countryCode = trimToNull(countryCode);
        if (countryCode != null) {
            countryCode = countryCode.toUpperCase(Locale.ROOT);
        }
    }

    /** Checked by @Valid; not part of the answer. */
    @JsonIgnore
    @AssertTrue(message = "latitude and longitude go together: send both or neither")
    public boolean isPositionComplete() {
        return (latitude == null) == (longitude == null);
    }
}
