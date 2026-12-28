package com.lfae.api.controllers;

import com.lfae.api.models.dto.EventDetailResponse;
import com.lfae.api.models.dto.EventSummaryResponse;
import com.lfae.api.services.PublicEventService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The events for the public website: anyone can read them, nobody writes here (the dashboard has its own routes). */
@RestController
@RequestMapping("/api/events")
public class EventController {

    private final PublicEventService publicEventService;

    public EventController(PublicEventService publicEventService) {
        this.publicEventService = publicEventService;
    }

    /** The published events that aren't over, the soonest first; ?lang=es picks the language. */
    @GetMapping
    public List<EventSummaryResponse> getEvents(@RequestParam(required = false) String lang) {
        return publicEventService.findUpcoming(lang);
    }

    /** One event's page; 404 if the slug is unknown, or the event is a draft, over or in the trash. */
    @GetMapping("/{slug}")
    public EventDetailResponse getEvent(
            @PathVariable String slug,
            @RequestParam(required = false) String lang) {
        return publicEventService.findBySlug(slug, lang);
    }
}
