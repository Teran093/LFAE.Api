package com.lfae.api.models.dto;

/**
 * An image ready to show: its public URL, its size (for NgOptimizedImage) and its texts in the
 * requested language. caption is null when there is none; the cover never has one.
 */
public record ImageResponse(
        String url,
        int width,
        int height,
        String alt,
        String caption
) {
}
