package com.lfae.api.controllers;

import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.GalleryOrderRequest;
import com.lfae.api.models.dto.ImageUpdateRequest;
import com.lfae.api.models.dto.ImageUploadRequest;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.ChurchImageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * A church's photos: owners and editors upload, edit, reorder and delete them (rules in
 * SecurityConfig). Reading them comes with the church. How it all works: docs/images.md.
 */
@RestController
@RequestMapping("/api/dashboard/churches/{id}")
public class ChurchImageController {
    private final ChurchImageService churchImageService;

    public ChurchImageController(ChurchImageService churchImageService) {
        this.churchImageService = churchImageService;
    }

    /**
     * A multipart request with two parts: "file", the WebP, and "data", the JSON of an
     * ImageUploadRequest (sent with Content-Type application/json). 201 with the photo.
     */
    @PostMapping(path = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DashboardImageResponse upload(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            @Valid @RequestPart("data") ImageUploadRequest request
    ) throws IOException {
        return churchImageService.upload(currentUser.id(), id, request, file.getBytes());
    }

    /** Saves a photo's texts (the whole list, so a language left out is deleted) and a cover's framing. */
    @PutMapping("/images/{imageId}")
    public DashboardImageResponse update(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @PathVariable UUID imageId,
            @Valid @RequestBody ImageUpdateRequest request
    ) {
        return churchImageService.update(currentUser.id(), id, imageId, request);
    }

    /** The gallery in a new order; 409 GALLERY_CHANGED if the list isn't exactly the gallery. */
    @PutMapping("/gallery")
    public List<DashboardImageResponse> reorderGallery(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @Valid @RequestBody GalleryOrderRequest request
    ) {
        return churchImageService.reorderGallery(currentUser.id(), id, request);
    }

    /** Deletes the photo for good: it is not kept in the trash. */
    @DeleteMapping("/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id, @PathVariable UUID imageId) {
        churchImageService.delete(currentUser.id(), id, imageId);
    }
}
