package com.lfae.api.controllers;

import com.lfae.api.models.dto.EventDto;
import com.lfae.api.services.EventService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Public, read-only events. */
// TODO: add the dashboard endpoints (/api/admin/events) with every translation of an event
@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping
    public List<EventDto> getEvents(@RequestParam(required = false) String lang) {
        return eventService.findUpcoming(lang);
    }

    @GetMapping("/{eventId}")
    public EventDto getEvent(@PathVariable UUID eventId, @RequestParam(required = false) String lang) {
        return eventService.findById(eventId, lang);
    }
}
