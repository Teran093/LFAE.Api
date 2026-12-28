package com.lfae.api.models.dto;

import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageTranslation;
import com.lfae.api.utils.Translations;

/**
 * An image ready to show: its public URL, its size (for NgOptimizedImage) and its texts in the
 * requested language. caption is null when there is none; the cover never has one. framing says which
 * part of a cover stays in view; a gallery photo is always centred.
 */
public record ImageResponse(
        String url,
        int width,
        int height,
        String alt,
        String caption,
        ImageFramingDto framing
) {
    /** The image's texts in `language`, or in `fallback` where one is missing. */
    public static ImageResponse of(Image image, String url, String language, String fallback) {
        String alt = Translations.pick(image.getTranslations(), language, fallback, ImageTranslation::getAltText);
        String caption = Translations.pick(image.getTranslations(), language, fallback, ImageTranslation::getCaption);
        return new ImageResponse(url, image.getWidth(), image.getHeight(), alt, caption, ImageFramingDto.of(image));
    }
}
