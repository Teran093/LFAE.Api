package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.EventAdminDto;
import com.lfae.api.models.dto.EventAdminRequest;
import com.lfae.api.models.dto.EventAdminSummaryDto;
import com.lfae.api.models.dto.EventTranslationRequest;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.CountryRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.repositories.LanguageRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

/** Dashboard management of events and all their translations. */
@Service
@Transactional(readOnly = true)
public class EventAdminService {

    private final EventRepository eventRepository;
    private final LanguageRepository languageRepository;
    private final CountryRepository countryRepository;
    private final DisplayLanguageResolver displayLanguageResolver;

    public EventAdminService(EventRepository eventRepository,
                             LanguageRepository languageRepository,
                             CountryRepository countryRepository,
                             DisplayLanguageResolver displayLanguageResolver) {
        this.eventRepository = eventRepository;
        this.languageRepository = languageRepository;
        this.countryRepository = countryRepository;
        this.displayLanguageResolver = displayLanguageResolver;
    }

    /** Every event, newest first, including drafts and past ones. */
    public List<EventAdminSummaryDto> findAll() {
        String defaultLang = displayLanguageResolver.defaultCode();
        List<String> activeLanguages = activeLanguageCodes();
        return eventRepository.findAllWithTranslations(Sort.by(Sort.Direction.DESC, "startDate")).stream()
                .map(event -> toSummary(event, defaultLang, activeLanguages))
                .toList();
    }

    public EventAdminDto findById(UUID id) {
        return toDto(find(id));
    }

    @Transactional
    public EventAdminDto create(EventAdminRequest request) {
        Event event = new Event();
        apply(event, request);
        // Flush so Hibernate sets creation_date (@CreationTimestamp) before it's returned
        return toDto(eventRepository.saveAndFlush(event));
    }

    /** Replaces the whole event: translations missing from the request are deleted. */
    @Transactional
    public EventAdminDto update(UUID id, EventAdminRequest request) {
        Event event = find(id);
        apply(event, request);
        eventRepository.flush();
        return toDto(event);
    }

    @Transactional
    public void delete(UUID id) {
        eventRepository.delete(find(id));
    }

    private Event find(UUID id) {
        return eventRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Event", id));
    }

    private void apply(Event event, EventAdminRequest request) {
        ZoneId zone = parseTimeZone(request.timeZone());
        Instant start = toInstant(request.startDate(), zone);
        Instant end = toInstant(request.endDate(), zone);
        if (end != null && end.isBefore(start)) {
            throw new BusinessValidationException("End date cannot be before start date", "EVENT_INVALID_DATES");
        }

        Map<Language, EventTranslationRequest> translations = resolveTranslations(request.translations());
        String defaultLang = displayLanguageResolver.defaultCode();
        if (!request.translations().containsKey(defaultLang)) {
            // Public reads fall back to it, so without it the event could show up with no text
            throw new BusinessValidationException(
                    "The event needs a translation in the default language (" + defaultLang + ")",
                    "EVENT_DEFAULT_TRANSLATION_REQUIRED");
        }

        event.setStartDate(start);
        event.setEndDate(end);
        event.setTimeZone(zone.getId());
        event.setActive(request.active());
        event.setCountry(resolveCountry(request.countryCode()));
        event.setCity(blankToNull(request.city()));
        event.setAddress(blankToNull(request.address()));

        event.retainTranslations(request.translations().keySet());
        translations.forEach((language, texts) ->
                event.putTranslation(language, texts.name().trim(), blankToNull(texts.description())));
    }

    /** Keys must be exact codes of existing languages ("es"); inactive ones are fine, to prepare them. */
    private Map<Language, EventTranslationRequest> resolveTranslations(Map<String, EventTranslationRequest> byCode) {
        Map<Language, EventTranslationRequest> result = new LinkedHashMap<>();
        byCode.forEach((code, texts) -> {
            Language language = Optional.ofNullable(code)
                    .filter(c -> c.matches("^[a-z]{2}$"))
                    .flatMap(languageRepository::findById)
                    .orElseThrow(() -> new BusinessValidationException(
                            "Unknown language: " + code, "UNKNOWN_LANGUAGE"));
            result.put(language, texts);
        });
        return result;
    }

    private Country resolveCountry(String code) {
        String value = blankToNull(code);
        if (value == null) {
            return null;
        }
        return countryRepository.findById(value.toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new BusinessValidationException("Unknown country: " + code, "UNKNOWN_COUNTRY"));
    }

    /** Only IANA region ids: fixed offsets like "+02:00" would ignore daylight saving time. */
    private static ZoneId parseTimeZone(String timeZone) {
        String value = timeZone.trim();
        if (!ZoneId.getAvailableZoneIds().contains(value)) {
            throw new BusinessValidationException("Unknown time zone: " + timeZone, "EVENT_INVALID_TIME_ZONE");
        }
        return ZoneId.of(value);
    }

    private EventAdminDto toDto(Event event) {
        ZoneId zone = ZoneId.of(event.getTimeZone());
        Map<String, EventTranslationRequest> translations = new TreeMap<>();
        for (EventTranslation t : event.getTranslations()) {
            translations.put(t.getLanguage().getCode(), new EventTranslationRequest(t.getName(), t.getDescription()));
        }
        return new EventAdminDto(
                event.getId(),
                event.getCreationDate(),
                toLocal(event.getStartDate(), zone),
                toLocal(event.getEndDate(), zone),
                event.getTimeZone(),
                event.isActive(),
                event.getCountry() == null ? null : event.getCountry().getCode(),
                event.getCity(),
                event.getAddress(),
                translations,
                missing(activeLanguageCodes(), translations.keySet()));
    }

    private static EventAdminSummaryDto toSummary(Event event, String defaultLang, List<String> activeLanguages) {
        ZoneId zone = ZoneId.of(event.getTimeZone());
        Map<String, String> names = new TreeMap<>();
        event.getTranslations().forEach(t -> names.put(t.getLanguage().getCode(), t.getName()));
        String name = names.getOrDefault(defaultLang, names.values().stream().findFirst().orElse(null));
        return new EventAdminSummaryDto(
                event.getId(),
                name,
                toLocal(event.getStartDate(), zone),
                toLocal(event.getEndDate(), zone),
                event.getTimeZone(),
                event.isActive(),
                List.copyOf(names.keySet()),
                missing(activeLanguages, names.keySet()));
    }

    private List<String> activeLanguageCodes() {
        return languageRepository.findByActiveTrue().stream().map(Language::getCode).sorted().toList();
    }

    private static List<String> missing(List<String> activeLanguages, Set<String> translated) {
        return activeLanguages.stream().filter(code -> !translated.contains(code)).toList();
    }

    private static Instant toInstant(LocalDateTime dateTime, ZoneId zone) {
        return dateTime == null ? null : dateTime.atZone(zone).toInstant();
    }

    private static LocalDateTime toLocal(Instant instant, ZoneId zone) {
        return instant == null ? null : instant.atZone(zone).toLocalDateTime();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
