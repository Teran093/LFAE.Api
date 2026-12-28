package com.lfae.api.services;

import com.lfae.api.models.entities.Event;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/** Says which day it is for the events, the same for the website and the dashboard. */
@Component
public class EventDays {

    // Where the ministry's day ends last. Events have no time zone, so in Spain or Germany one may stay
    // an hour longer, but none leaves the website before its last day is over
    private static final ZoneId LAST_TO_END = ZoneId.of("Europe/Lisbon");

    private final Clock clock;

    public EventDays(Clock clock) {
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.now(clock.withZone(LAST_TO_END));
    }

    /** Whether its last day has passed. */
    public boolean isOver(Event event) {
        return isOver(event.lastDay());
    }

    /** The same for an event whose last day is this one. */
    public boolean isOver(LocalDate lastDay) {
        return lastDay.isBefore(today());
    }
}
