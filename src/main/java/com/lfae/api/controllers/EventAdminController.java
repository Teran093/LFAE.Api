package com.lfae.api.controllers;

import com.lfae.api.models.dto.EventAdminDto;
import com.lfae.api.models.dto.EventAdminRequest;
import com.lfae.api.models.dto.EventAdminSummaryDto;
import com.lfae.api.services.EventAdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Dashboard endpoints for events, with every translation. */
// TODO: protect /api/admin/** when Spring Security is added
@RestController
@RequestMapping("/api/admin/events")
public class EventAdminController {

    private final EventAdminService eventAdminService;

    public EventAdminController(EventAdminService eventAdminService) {
        this.eventAdminService = eventAdminService;
    }

    @GetMapping
    public List<EventAdminSummaryDto> getEvents() {
        return eventAdminService.findAll();
    }

    @GetMapping("/{eventId}")
    public EventAdminDto getEvent(@PathVariable UUID eventId) {
        return eventAdminService.findById(eventId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EventAdminDto createEvent(@Valid @RequestBody EventAdminRequest request) {
        return eventAdminService.create(request);
    }

    @PutMapping("/{eventId}")
    public EventAdminDto updateEvent(@PathVariable UUID eventId, @Valid @RequestBody EventAdminRequest request) {
        return eventAdminService.update(eventId, request);
    }

    @DeleteMapping("/{eventId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEvent(@PathVariable UUID eventId) {
        eventAdminService.delete(eventId);
    }
}
