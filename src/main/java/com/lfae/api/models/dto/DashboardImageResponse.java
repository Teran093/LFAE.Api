package com.lfae.api.models.dto;

import java.util.List;
import java.util.UUID;

/**
 * A church's photo for the dashboard: its address, its size and every text as stored, the default
 * language first.
 */
public record DashboardImageResponse(
        UUID id,
        String url,
        int width,
        int height,
        List<ImageTranslationResponse> translations) {
}
