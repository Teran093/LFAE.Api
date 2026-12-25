package com.lfae.api.controllers;

import com.lfae.api.models.dto.TrashedChurchResponse;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.ChurchTrashService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** The churches' trash, owners only (rules in SecurityConfig). Moving a church here is DELETE on DashboardChurchController. */
@RestController
@RequestMapping("/api/dashboard/churches/trash")
public class ChurchTrashController {
    private final ChurchTrashService churchTrashService;

    public ChurchTrashController(ChurchTrashService churchTrashService) {
        this.churchTrashService = churchTrashService;
    }

    /** Every church in the trash, the next to be deleted first; ?lang=es picks the dashboard's language. */
    @GetMapping
    public List<TrashedChurchResponse> findAll(@RequestParam(required = false) String lang) {
        return churchTrashService.findAll(lang);
    }

    /** Puts the church back on the website as it was; 404 if it isn't in the trash. */
    @PostMapping("/{id}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restore(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id) {
        churchTrashService.restore(currentUser.id(), id);
    }

    /** Deletes the church for good, keeping its consents as proof; 404 if it isn't in the trash. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void purge(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id) {
        churchTrashService.purge(currentUser.id(), id);
    }
}
