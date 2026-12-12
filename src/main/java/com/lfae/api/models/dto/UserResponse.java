package com.lfae.api.models.dto;

import com.lfae.api.models.entities.Role;

import java.time.Instant;
import java.util.UUID;

/**
 * A user as owners see it on the dashboard. linkedToGoogle says whether a Google account is linked,
 * never which one; lastLoginAt is null until their first sign-in.
 */
public record UserResponse(
        UUID id,
        String email,
        String displayName,
        Role role,
        boolean active,
        boolean linkedToGoogle,
        Instant lastLoginAt,
        Instant createdAt) {
}
