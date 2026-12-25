package com.lfae.api.models.dto;

import java.util.List;
import java.util.UUID;

/**
 * One meeting type for the owners' form: every name as stored, with no fallback.
 *
 * @param translations the default language first, then the others by code
 * @param usedBy       the churches with a meeting of this type, those in the trash included
 */
public record MeetingTypeResponse(
        UUID id,
        List<MeetingTypeTranslationResponse> translations,
        List<ChurchReferenceResponse> usedBy) {
}
