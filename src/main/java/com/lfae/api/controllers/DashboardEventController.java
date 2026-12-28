package com.lfae.api.controllers;

import com.lfae.api.models.dto.DashboardEventResponse;
import com.lfae.api.models.dto.DashboardEventSummaryResponse;
import com.lfae.api.models.dto.DuplicateEventRequest;
import com.lfae.api.models.dto.EventRequest;
import com.lfae.api.models.dto.PublishRequest;
import com.lfae.api.models.dto.SlugSuggestionResponse;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.DashboardEventService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Managing events: every signed-in user reads, writes and publishes them; owners and editors move them to
 * the trash (rules in SecurityConfig).
 */
@RestController
@RequestMapping("/api/dashboard/events")
public class DashboardEventController {
    private final DashboardEventService dashboardEventService;

    public DashboardEventController(DashboardEventService dashboardEventService) {
        this.dashboardEventService = dashboardEventService;
    }

    /** Every event not in the trash, drafts and past ones too; ?lang=es picks the dashboard's language. */
    @GetMapping
    public List<DashboardEventSummaryResponse> findAll(@RequestParam(required = false) String lang) {
        return dashboardEventService.findAll(lang);
    }

    /** One event with every translation, for the form; 404 if it's unknown or in the trash. */
    @GetMapping("/{id}")
    public DashboardEventResponse findById(@PathVariable UUID id) {
        return dashboardEventService.findById(id);
    }

    /** A free slug from what the form has so far; its slug is null while nothing usable is typed. */
    @GetMapping("/slug-suggestion")
    public SlugSuggestionResponse suggestSlug(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Integer year
    ) {
        return new SlugSuggestionResponse(dashboardEventService.suggestSlug(title, year));
    }

    /** 201 with Location pointing to the new event, a draft until it's published. */
    @PostMapping
    public ResponseEntity<DashboardEventResponse> create(
            @AuthenticationPrincipal LfaeUser currentUser,
            @Valid @RequestBody EventRequest request
    ) {
        DashboardEventResponse created = dashboardEventService.create(currentUser.id(), request);
        return ResponseEntity.created(URI.create("/api/dashboard/events/" + created.id())).body(created);
    }

    /** A new draft like this event, on the days sent. 201 with Location, as create. */
    @PostMapping("/{id}/duplicate")
    public ResponseEntity<DashboardEventResponse> duplicate(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @Valid @RequestBody DuplicateEventRequest request
    ) {
        DashboardEventResponse created = dashboardEventService.duplicate(currentUser.id(), id, request);
        return ResponseEntity.created(URI.create("/api/dashboard/events/" + created.id())).body(created);
    }

    /** Saves the whole form: a field sent empty is emptied. A published event changes on the website at once. */
    @PutMapping("/{id}")
    public DashboardEventResponse update(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @Valid @RequestBody EventRequest request
    ) {
        return dashboardEventService.update(currentUser.id(), id, request);
    }

    /** Moves the event to the trash, not deleted for good; 404 if it's already there. Owners and editors only. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void moveToTrash(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id) {
        dashboardEventService.moveToTrash(currentUser.id(), id);
    }

    /** Puts the event on the website, or takes it off. */
    @PutMapping("/{id}/published")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setPublished(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @Valid @RequestBody PublishRequest request
    ) {
        dashboardEventService.setPublished(currentUser.id(), id, request.published());
    }
}
