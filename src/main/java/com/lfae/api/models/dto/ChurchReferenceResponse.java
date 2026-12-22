package com.lfae.api.models.dto;

import java.util.UUID;

/**
 * Just enough of a church to name it and link to it in the dashboard.
 *
 * @param name in the default language
 */
public record ChurchReferenceResponse(
        UUID id,
        String name,
        String city) {
}
