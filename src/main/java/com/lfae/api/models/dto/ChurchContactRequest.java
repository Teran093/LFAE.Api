package com.lfae.api.models.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * The contact a church publishes: a name, plus an email, a phone or both. A church without one sends
 * no contact at all (null), never an empty one.
 *
 * @param phone      as it will be read: "+351 912 345 678"
 * @param newConsent only when the form records a new one: a new contact, a new email or phone, or
 *                   another person. Null keeps the current one. It isn't called like the answer's
 *                   currentConsent on purpose: sending back what was read must not record it again
 */
public record ChurchContactRequest(
        @NotBlank
        @Size(max = 100)
        String name,
        @Email
        @Size(max = 254)
        String email,
        @Size(max = 30)
        @Pattern(regexp = "^\\+?[0-9(][0-9 ().-]{5,}$")
        String phone,
        @Valid
        NewConsentRequest newConsent) {

    // Runs before validation. The email is lowercase as the table stores it, so "Ana@…" isn't a change
    public ChurchContactRequest {
        name = trimToNull(name);
        email = trimToNull(email);
        if (email != null) {
            email = email.toLowerCase(Locale.ROOT);
        }
        phone = trimToNull(phone);
    }

    /** Checked by @Valid: a name alone is no way to reach anyone. */
    @AssertTrue(message = "a contact needs an email or a phone")
    public boolean isReachable() {
        return email != null || phone != null;
    }
}
