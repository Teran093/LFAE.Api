package com.lfae.api.models.dto;

import com.lfae.api.models.entities.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * What an owner sends to add a user. Only these fields: id, active and the dates are the API's.
 * Invalid values are a 400 before the controller runs (@Valid).
 */
public record CreateUserRequest(
        @NotBlank
        @Email
        @Size(max = 254)
        String email,
        @NotBlank
        @Size(max = 100)
        String displayName,
        @NotNull
        Role role) {

    // Runs before validation, so @Email accepts "ana@example.com " and @Size counts the trimmed text
    public CreateUserRequest {
        email = email == null ? null : email.trim();
        displayName = displayName == null ? null : displayName.trim();
    }
}
