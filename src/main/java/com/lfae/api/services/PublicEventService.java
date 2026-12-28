package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.CountryResponse;
import com.lfae.api.models.dto.EventDetailResponse;
import com.lfae.api.models.dto.EventPlaceResponse;
import com.lfae.api.models.dto.EventSummaryResponse;
import com.lfae.api.models.dto.ImageResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventImage;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.RegistrationStatus;
import com.lfae.api.repositories.EventImageRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.storage.ImageUrls;
import com.lfae.api.utils.Texts;
import com.lfae.api.utils.Translations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * The events as the website shows them: published and not over yet, with every text in the requested
 * language. A missing text falls back on its own, like the churches' (see PublicChurchService).
 */
@Service
@Transactional(readOnly = true)
public class PublicEventService {

    // Where the ministry's day ends last. Events have no time zone, so in Spain or Germany one may stay
    // an hour or two longer, but none leaves the website before its last day is over
    private static final ZoneId LAST_TO_END = ZoneId.of("Europe/Lisbon");

    private final EventRepository eventRepository;
    private final EventImageRepository eventImageRepository;
    private final CountryNameService countryNameService;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final ImageUrls imageUrls;
    private final Clock clock;

    public PublicEventService(EventRepository eventRepository,
                              EventImageRepository eventImageRepository,
                              CountryNameService countryNameService,
                              DisplayLanguageResolver displayLanguageResolver,
                              ImageUrls imageUrls,
                              Clock clock) {
        this.eventRepository = eventRepository;
        this.eventImageRepository = eventImageRepository;
        this.countryNameService = countryNameService;
        this.displayLanguageResolver = displayLanguageResolver;
        this.imageUrls = imageUrls;
        this.clock = clock;
    }

    /** The published events that aren't over, the soonest first. */
    public List<EventSummaryResponse> findUpcoming(String lang) {
        String language = displayLanguageResolver.resolve(lang);
        String fallback = displayLanguageResolver.defaultCode();
        List<Event> events = eventRepository.findUpcoming(today());

        // Two queries for the whole list, not two per event
        Map<String, String> countryNames = countryNameService.namesIn(language, fallback);
        Map<UUID, Image> covers = coversOf(events);

        List<EventSummaryResponse> result = new ArrayList<>();
        for (Event event : events) {
            result.add(new EventSummaryResponse(
                    event.getSlug(),
                    text(event, language, fallback, EventTranslation::getTitle),
                    text(event, language, fallback, EventTranslation::getSummary),
                    event.getStartDate(),
                    event.getEndDate(),
                    event.getStartTime(),
                    event.getEndTime(),
                    place(event, language, fallback, countryNames),
                    event.getRegistration(),
                    openForm(event),
                    cover(covers.get(event.getId()), language, fallback)));
        }
        return result;
    }

    /** One event's page. A draft, an event that is over or in the trash, or an unknown slug is a 404. */
    public EventDetailResponse findBySlug(String slug, String lang) {
        String language = displayLanguageResolver.resolve(lang);
        String fallback = displayLanguageResolver.defaultCode();

        Event event = eventRepository.findUpcomingBySlug(slug, today())
                .orElseThrow(() -> new ResourceNotFoundException("Event", slug));

        return new EventDetailResponse(
                event.getSlug(),
                text(event, language, fallback, EventTranslation::getTitle),
                text(event, language, fallback, EventTranslation::getSummary),
                event.getStartDate(),
                event.getEndDate(),
                event.getStartTime(),
                event.getEndTime(),
                place(event, language, fallback, countryNameService.namesIn(language, fallback)),
                event.getRegistration(),
                openForm(event),
                cover(coversOf(List.of(event)).get(event.getId()), language, fallback),
                Texts.paragraphs(text(event, language, fallback, EventTranslation::getDescription)));
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(LAST_TO_END));
    }

    private static String text(Event event, String language, String fallback, Function<EventTranslation, String> text) {
        return Translations.pick(event.getTranslations(), language, fallback, text);
    }

    private static EventPlaceResponse place(Event event, String language, String fallback, Map<String, String> countryNames) {
        Church church = event.getChurch();
        if (church == null) {
            return new EventPlaceResponse(
                    null,
                    event.getVenue(),
                    event.getAddress(),
                    event.cityIn(language),
                    CountryNameService.toResponse(event.getCountry().getCode(), countryNames),
                    event.getLatitude(),
                    event.getLongitude());
        }

        // The page of a church in the trash is a 404, so it isn't linked
        EventPlaceResponse.ChurchLink link = null;
        if (!church.isInTrash()) {
            String name = Translations.pick(church.getTranslations(), language, fallback, ChurchTranslation::getName);
            link = new EventPlaceResponse.ChurchLink(church.getSlug(), name);
        }
        CountryResponse country = CountryNameService.toResponse(church.getCountry().getCode(), countryNames);
        return new EventPlaceResponse(link, null, church.getAddress(), church.cityIn(language), country,
                church.getLatitude(), church.getLongitude());
    }

    // Once registration closes, the form is only for the dashboard
    private static String openForm(Event event) {
        if (event.getRegistration() == RegistrationStatus.OPEN) {
            return event.getRegistrationUrl();
        }
        return null;
    }

    private ImageResponse cover(Image image, String language, String fallback) {
        if (image == null) {
            return null;
        }
        return ImageResponse.of(image, imageUrls.of(image.getStorageKey()), language, fallback);
    }

    private Map<UUID, Image> coversOf(List<Event> events) {
        List<UUID> ids = new ArrayList<>();
        for (Event event : events) {
            ids.add(event.getId());
        }

        Map<UUID, Image> covers = new HashMap<>();
        for (EventImage cover : eventImageRepository.findByEvent_IdIn(ids)) {
            covers.put(cover.getEvent().getId(), cover.getImage());
        }
        return covers;
    }
}
