package com.lfae.api.models.dto;

import java.util.List;

/**
 * One country for the owners' form: every name as stored, with no fallback.
 *
 * @param translations the default language first, then the others by code
 * @param usedBy       the churches in this country, those in the trash included
 */
public record DashboardCountryResponse(
        String code,
        List<CountryTranslationResponse> translations,
        List<ChurchReferenceResponse> usedBy) {
}
