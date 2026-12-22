package com.lfae.api.models.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Moves every meeting of a type to another one and then deletes the first type.
 *
 * @param replacementId the type that stays
 */
public record ReplaceMeetingTypeRequest(
        @NotNull
        UUID replacementId) {
}
