package com.lfae.api.models.dto;

import java.util.List;
import java.util.UUID;

/**
 * A church's photo for the dashboard: its address, its size, its framing (centred for a gallery
 * photo) and every text as stored, the default language first.
 */
public record DashboardImageResponse(
        UUID id,
        String url,
        int width,
        int height,
        ImageFramingDto framing,
        List<ImageTranslationResponse> translations) {
}
