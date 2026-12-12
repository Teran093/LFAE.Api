package com.lfae.api.models.dto;

import com.lfae.api.models.entities.Role;

import java.util.UUID;

/** The signed-in user, as GET /api/me answers it: the client can't read the session cookie itself. */
public record MeResponse(
        UUID id,
        String email,
        String displayName,
        Role role
) {
}
