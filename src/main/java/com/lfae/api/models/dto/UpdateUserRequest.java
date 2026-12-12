package com.lfae.api.models.dto;

import com.lfae.api.models.entities.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * A PATCH: only the fields being changed are sent, and a missing (null) one is left as it is.
 * min = 1 refuses a blank name or email once trimmed; null passes, as it means "no change".
 */
public record UpdateUserRequest(
        @Email
        @Size(min = 1, max = 254)
        String email,
        @Size(min = 1, max = 100)
        String displayName,
        Role role,
        Boolean active) {

    // Runs before validation, like in CreateUserRequest
    public UpdateUserRequest {
        email = email == null ? null : email.trim();
        displayName = displayName == null ? null : displayName.trim();
    }
}
