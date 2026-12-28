package com.lfae.api.models.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.lfae.api.models.entities.RegistrationStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * The dashboard's event form, the same for creating and editing: it always sends every field.
 * Publishing isn't part of it (see PublishRequest). The rules that need the database (the English
 * title, a free slug, a known church or country) are checked by the service.
 *
 * @param slug            the public URL (/events/conference-2027): lowercase letters, digits and single hyphens
 * @param endDate         the last day; null, or the same as startDate, for a one-day event
 * @param startTime       on the first day, local to the place, "20:00"; null when it isn't known
 * @param endTime         on the last day; after midnight means the next day, so endDate is needed
 * @param churchId        the church where it takes place; null for a place of its own
 * @param place           its own place; null at a church
 * @param registrationUrl the form: https only. Required while registration is open
 * @param translations    one entry per language; English must have a title
 * @param version         when editing, the one the form was opened with. Ignored when creating
 */
public record EventRequest(
        @NotBlank
        @Size(max = 100)
        @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$")
        String slug,
        @NotNull
        LocalDate startDate,
        LocalDate endDate,
        @JsonFormat(pattern = "HH:mm")
        LocalTime startTime,
        @JsonFormat(pattern = "HH:mm")
        LocalTime endTime,
        UUID churchId,
        @Valid
        EventPlaceDto place,
        @NotNull
        RegistrationStatus registration,
        @Size(max = 500)
        @Pattern(regexp = "^https://\\S+$")
        String registrationUrl,
        @NotNull
        List<@NotNull @Valid EventTranslationDto> translations,
        Integer version) {

    // Runs before validation, and leaves the form as it will be stored, so both can be compared
    public EventRequest {
        slug = trimToNull(slug);
        registrationUrl = trimToNull(registrationUrl);
        if (registration == RegistrationStatus.NOT_NEEDED) {
            registrationUrl = null;
        }
        if (startDate != null && startDate.equals(endDate)) {
            endDate = null;
        }
    }

    /** Checked by @Valid, like the two below; the database checks them too. */
    @AssertTrue(message = "the end must come after the start, and an end time needs a start time")
    public boolean isInOrder() {
        if (endTime != null && startTime == null) {
            return false;
        }
        if (endDate == null) {
            return endTime == null || endTime.isAfter(startTime);
        }
        // Without a start date, its own @NotNull already says so
        return startDate == null || endDate.isAfter(startDate);
    }

    @AssertTrue(message = "an event takes place at a church or at a place of its own: send one of them")
    public boolean isInOnePlace() {
        return (churchId == null) != (place == null);
    }

    @AssertTrue(message = "open registration needs the address of its form")
    public boolean isRegistrationComplete() {
        return registration != RegistrationStatus.OPEN || registrationUrl != null;
    }
}
