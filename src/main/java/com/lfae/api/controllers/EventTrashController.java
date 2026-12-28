package com.lfae.api.controllers;

import com.lfae.api.models.dto.TrashedEventResponse;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.EventTrashService;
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

/** The events' trash, owners only (rules in SecurityConfig). Moving an event here is DELETE on DashboardEventController. */
@RestController
@RequestMapping("/api/dashboard/events/trash")
public class EventTrashController {
    private final EventTrashService eventTrashService;

    public EventTrashController(EventTrashService eventTrashService) {
        this.eventTrashService = eventTrashService;
    }

    /** Every event in the trash, the next to be deleted first; ?lang=es picks the dashboard's language. */
    @GetMapping
    public List<TrashedEventResponse> findAll(@RequestParam(required = false) String lang) {
        return eventTrashService.findAll(lang);
    }

    /** Puts the event back as it was; 404 if it isn't in the trash, 409 if its church is and it's still to come. */
    @PostMapping("/{id}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restore(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id) {
        eventTrashService.restore(currentUser.id(), id);
    }

    /** Deletes the event for good, with its cover; 404 if it isn't in the trash. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void purge(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id) {
        eventTrashService.purge(currentUser.id(), id);
    }
}
