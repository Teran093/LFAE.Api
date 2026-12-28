package com.lfae.api.models.dto;

import com.lfae.api.models.entities.Image;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * Which part of a photo stays in view when its box has another shape. The file is never cropped: the
 * website uses these numbers as CSS (docs/images.md, "The cover's framing").
 *
 * @param focusX the point that stays in view, in % from the left edge; 50 is the middle
 * @param focusY the same, in % from the top edge
 * @param zoom   1 shows as much of the photo as fits, 2 is twice as close
 */
public record ImageFramingDto(
        @NotNull
        @DecimalMin("0")
        @DecimalMax("100")
        @Digits(integer = 3, fraction = 2)
        BigDecimal focusX,
        @NotNull
        @DecimalMin("0")
        @DecimalMax("100")
        @Digits(integer = 3, fraction = 2)
        BigDecimal focusY,
        @NotNull
        @DecimalMin("1")
        @DecimalMax("2")
        @Digits(integer = 1, fraction = 2)
        BigDecimal zoom) {

    /** The framing stored with the photo. */
    public static ImageFramingDto of(Image image) {
        return new ImageFramingDto(image.getFocusX(), image.getFocusY(), image.getZoom());
    }
}
