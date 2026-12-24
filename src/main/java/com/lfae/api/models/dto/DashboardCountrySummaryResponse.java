package com.lfae.api.models.dto;

import java.util.List;

/**
 * A country in the dashboard's list.
 *
 * @param name         in the dashboard's language, falling back to the default one
 * @param translations every name as stored, the default language first
 * @param churchCount  churches in this country, those in the trash included: they keep it from being deleted
 */
public record DashboardCountrySummaryResponse(
        String code,
        String name,
        List<CountryTranslationResponse> translations,
        long churchCount) {
}
