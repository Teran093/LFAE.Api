package com.lfae.api.models.dto;

/**
 * A church's contact as the dashboard form shows it, with the consent that allows publishing it.
 * The website gets ChurchContactResponse instead, which never mentions the consent.
 */
public record DashboardChurchContactResponse(
        String name,
        String email,
        String phone,
        ConsentResponse currentConsent) {
}
