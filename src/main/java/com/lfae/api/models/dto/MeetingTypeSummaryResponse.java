package com.lfae.api.models.dto;

import java.util.UUID;

/**
 * A meeting type in the catalog's list and the church form's dropdown, in the dashboard's language
 * (falling back to the default one).
 *
 * @param churchCount churches with a meeting of this type, those in the trash included: they also
 *                    keep it from being deleted
 */
public record MeetingTypeSummaryResponse(
        UUID id,
        String name,
        long churchCount) {
}
