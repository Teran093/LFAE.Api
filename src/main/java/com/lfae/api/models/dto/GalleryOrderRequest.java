package com.lfae.api.models.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * The gallery's new order.
 *
 * @param imageIds every gallery photo's id, the first shown first; exactly the photos the gallery has
 */
public record GalleryOrderRequest(
        @NotNull
        List<@NotNull UUID> imageIds) {
}
