package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ChurchType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * The dashboard's church form, the same for creating and editing: it always sends every field.
 * Invalid values are a 400 before the controller runs (@Valid); the rules that need the database
 * (the English name, a free slug, a known country) are checked by the service.
 *
 * @param slug         the public URL (/churches/lisboa): lowercase letters, digits and single hyphens
 * @param countryCode  "PT"; lowercase is accepted and turned to uppercase
 * @param city         the local name ("Lisboa"); its translations go in translations
 * @param latitude     both coordinates or neither: some churches meet in homes and have no map position
 * @param translations one entry per language; English must have a name
 * @param contact      null when the church has none: if it had one, it's deleted and its consent withdrawn
 * @param meetings     every weekly meeting, empty for none: the list replaces the stored one
 * @param version      when editing, the one the form was opened with: an older one is refused, and so
 *                     is none. Ignored when creating
 */
public record ChurchRequest(
        @NotNull
        ChurchType type,
        @NotBlank
        @Size(max = 100)
        @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$")
        String slug,
        @NotBlank
        @Pattern(regexp = "^[A-Z]{2}$")
        String countryCode,
        @NotBlank
        @Size(max = 100)
        String city,
        @Size(max = 255)
        String address,
        @DecimalMin("-90")
        @DecimalMax("90")
        @Digits(integer = 2, fraction = 6)
        BigDecimal latitude,
        @DecimalMin("-180")
        @DecimalMax("180")
        @Digits(integer = 3, fraction = 6)
        BigDecimal longitude,
        @NotNull
        List<@NotNull @Valid ChurchTranslationRequest> translations,
        @Valid
        ChurchContactRequest contact,
        @NotNull
        List<@NotNull @Valid ChurchMeetingRequest> meetings,
        Integer version) {

    // Runs before validation, so the checks see the cleaned values
    public ChurchRequest {
        slug = trimToNull(slug);
        countryCode = trimToNull(countryCode);
        if (countryCode != null) {
            countryCode = countryCode.toUpperCase(Locale.ROOT);
        }
        city = trimToNull(city);
        address = trimToNull(address);
    }

    /** Checked by @Valid: a map position needs both coordinates (the database checks it too). */
    @AssertTrue(message = "latitude and longitude go together: send both or neither")
    public boolean isPositionComplete() {
        boolean hasLatitude = latitude != null;
        boolean hasLongitude = longitude != null;
        return hasLatitude == hasLongitude;
    }
}
