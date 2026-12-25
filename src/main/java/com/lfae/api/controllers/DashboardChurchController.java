package com.lfae.api.controllers;

import com.lfae.api.models.dto.ChurchRequest;
import com.lfae.api.models.dto.DashboardChurchResponse;
import com.lfae.api.models.dto.DashboardChurchSummaryResponse;
import com.lfae.api.models.dto.SlugSuggestionResponse;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.DashboardChurchService;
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

/** Managing churches: every signed-in user reads them, owners and editors write (rules in SecurityConfig). */
@RestController
@RequestMapping("/api/dashboard/churches")
public class DashboardChurchController {
    private final DashboardChurchService dashboardChurchService;

    public DashboardChurchController(DashboardChurchService dashboardChurchService) {
        this.dashboardChurchService = dashboardChurchService;
    }

    /** Every church not in the trash; ?lang=es picks the dashboard's language, active or not. */
    @GetMapping
    public List<DashboardChurchSummaryResponse> findAll(@RequestParam(required = false) String lang) {
        return dashboardChurchService.findAll(lang);
    }

    /** One church with every translation and its contact, for the form; 404 if it's unknown or in the trash. */
    @GetMapping("/{id}")
    public DashboardChurchResponse findById(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id) {
        return dashboardChurchService.findById(id, currentUser.role());
    }

    /** A free slug from what the form has so far; its slug is null while nothing usable is typed. */
    @GetMapping("/slug-suggestion")
    public SlugSuggestionResponse suggestSlug(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String name
    ) {
        return new SlugSuggestionResponse(dashboardChurchService.suggestSlug(city, name));
    }

    /** 201 with Location pointing to the new church, which is on the website at once. */
    @PostMapping
    public ResponseEntity<DashboardChurchResponse> create(
            @AuthenticationPrincipal LfaeUser currentUser,
            @Valid @RequestBody ChurchRequest request
    ) {
        DashboardChurchResponse created = dashboardChurchService.create(currentUser.id(), request);
        return ResponseEntity.created(URI.create("/api/dashboard/churches/" + created.id())).body(created);
    }

    /** Saves the whole form: a field sent empty is emptied. Answers the church as it is afterwards. */
    @PutMapping("/{id}")
    public DashboardChurchResponse update(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @Valid @RequestBody ChurchRequest request
    ) {
        return dashboardChurchService.update(currentUser.id(), id, request);
    }

    /** Moves the church to the trash, not deleted for good; 404 if it's already there. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void moveToTrash(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id) {
        dashboardChurchService.moveToTrash(currentUser.id(), id);
    }
}
