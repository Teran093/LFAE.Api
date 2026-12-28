package com.lfae.api.controllers;

import com.lfae.api.models.dto.CoverUploadRequest;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.ImageUpdateRequest;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.EventImageService;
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
import java.util.UUID;

/**
 * An event's cover: every signed-in user uploads, edits and deletes it (rules in SecurityConfig).
 * Reading it comes with the event. How it all works: docs/images.md.
 */
@RestController
@RequestMapping("/api/dashboard/events/{id}/cover")
public class EventCoverController {
    private final EventImageService eventImageService;

    public EventCoverController(EventImageService eventImageService) {
        this.eventImageService = eventImageService;
    }

    /** Multipart, as a church's photo: "file" and "data" (a CoverUploadRequest). Replaces the old cover; 201. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DashboardImageResponse upload(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            @Valid @RequestPart("data") CoverUploadRequest request
    ) throws IOException {
        return eventImageService.upload(currentUser.id(), id, request, file.getBytes());
    }

    /** Saves the cover's texts and framing; 404 if another photo has replaced it. */
    @PutMapping("/{imageId}")
    public DashboardImageResponse update(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @PathVariable UUID imageId,
            @Valid @RequestBody ImageUpdateRequest request
    ) {
        return eventImageService.update(currentUser.id(), id, imageId, request);
    }

    /** Deletes the cover for good: it is not kept in the trash. */
    @DeleteMapping("/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id, @PathVariable UUID imageId) {
        eventImageService.delete(currentUser.id(), id, imageId);
    }
}
