package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.EventDto;
import com.lfae.api.models.dto.TranslatedEventRow;
import com.lfae.api.repositories.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/** Public reads of events, translated into the visitor's language. */
@Service
@Transactional(readOnly = true)
public class EventService {

    private final EventRepository eventRepository;
    private final DisplayLanguageResolver displayLanguageResolver;

    public EventService(EventRepository eventRepository, DisplayLanguageResolver displayLanguageResolver) {
        this.eventRepository = eventRepository;
        this.displayLanguageResolver = displayLanguageResolver;
    }

    /** Active events that haven't ended yet: past events are never shown on the site. */
    public List<EventDto> findUpcoming(String lang) {
        return eventRepository.findUpcomingTranslated(
                        displayLanguageResolver.resolve(lang), displayLanguageResolver.defaultCode(), Instant.now())
                .stream()
                .map(EventService::toDto)
                .toList();
    }

    /** One active event, past ones included (shared links keep working). */
    public EventDto findById(UUID id, String lang) {
        return eventRepository.findTranslatedById(
                        id, displayLanguageResolver.resolve(lang), displayLanguageResolver.defaultCode())
                .map(EventService::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("Event", id));
    }

    private static EventDto toDto(TranslatedEventRow row) {
        ZoneId zone = ZoneId.of(row.timeZone());
        return new EventDto(
                row.id(),
                row.contentLanguage(),
                row.name(),
                row.description(),
                row.countryCode(),
                row.countryName(),
                row.city(),
                row.address(),
                atZone(row.startDate(), zone),
                atZone(row.endDate(), zone),
                row.timeZone());
    }

    private static OffsetDateTime atZone(Instant instant, ZoneId zone) {
        return instant == null ? null : instant.atZone(zone).toOffsetDateTime();
    }
}
