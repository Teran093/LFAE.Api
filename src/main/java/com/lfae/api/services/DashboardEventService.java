package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.CountryResponse;
import com.lfae.api.models.dto.DashboardEventResponse;
import com.lfae.api.models.dto.DashboardEventSummaryResponse;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.DuplicateEventRequest;
import com.lfae.api.models.dto.EventPlaceDto;
import com.lfae.api.models.dto.EventRequest;
import com.lfae.api.models.dto.EventTranslationDto;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.RegistrationStatus;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.CountryRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.utils.Languages;
import com.lfae.api.utils.Numbers;
import com.lfae.api.utils.Slugs;
import com.lfae.api.utils.Translations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The events as the dashboard manages them, with the same rules as the churches: the form gets every
 * translation as stored, with no fallback, and an outdated form is refused.
 */
@Service
@Transactional(readOnly = true)
public class DashboardEventService {

    private final EventRepository eventRepository;
    private final ChurchRepository churchRepository;
    private final CountryRepository countryRepository;
    private final LanguageRepository languageRepository;
    private final ActivityLogRepository activityLogRepository;
    private final EventImageService eventImageService;
    private final CountryNameService countryNameService;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final EventDays eventDays;
    private final Clock clock;

    public DashboardEventService(EventRepository eventRepository,
                                 ChurchRepository churchRepository,
                                 CountryRepository countryRepository,
                                 LanguageRepository languageRepository,
                                 ActivityLogRepository activityLogRepository,
                                 EventImageService eventImageService,
                                 CountryNameService countryNameService,
                                 DisplayLanguageResolver displayLanguageResolver,
                                 EventDays eventDays,
                                 Clock clock) {
        this.eventRepository = eventRepository;
        this.churchRepository = churchRepository;
        this.countryRepository = countryRepository;
        this.languageRepository = languageRepository;
        this.activityLogRepository = activityLogRepository;
        this.eventImageService = eventImageService;
        this.countryNameService = countryNameService;
        this.displayLanguageResolver = displayLanguageResolver;
        this.eventDays = eventDays;
        this.clock = clock;
    }

    /**
     * Every event not in the trash, drafts included, in the dashboard's language: first those to come,
     * the soonest first; then the past ones, the latest first.
     */
    public List<DashboardEventSummaryResponse> findAll(String lang) {
        String language = displayLanguageResolver.resolveForDashboard(lang);
        String fallback = displayLanguageResolver.defaultCode();
        Map<String, String> countryNames = countryNameService.namesIn(language, fallback);

        List<DashboardEventSummaryResponse> toCome = new ArrayList<>();
        List<DashboardEventSummaryResponse> past = new ArrayList<>();
        for (Event event : eventRepository.findOutsideTrash()) {
            DashboardEventSummaryResponse summary = toSummary(event, language, fallback, countryNames);
            if (summary.over()) {
                past.add(summary);
            } else {
                toCome.add(summary);
            }
        }

        // The slug only keeps two events of the same day in a stable order
        Comparator<DashboardEventSummaryResponse> soonestFirst =
                Comparator.comparing(DashboardEventSummaryResponse::startDate).thenComparing(DashboardEventSummaryResponse::slug);
        toCome.sort(soonestFirst);
        past.sort(soonestFirst.reversed());
        toCome.addAll(past);
        return toCome;
    }

    /** One event for the form. An event in the trash is not found. */
    public DashboardEventResponse findById(UUID id) {
        Event event = eventRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event", id));
        return toResponse(event, eventImageService.findCover(id));
    }

    /**
     * A free slug for the form: from the title, with the year when last year's event has it
     * ("youth-day", "youth-day-2028", "youth-day-2028-2"). Null when the title gives no usable one.
     */
    public String suggestSlug(String title, Integer year) {
        String fromTitle = Slugs.fromText(title);
        if (fromTitle == null) {
            return null;
        }
        String withYear = title;
        if (year != null && !fromTitle.contains(year.toString())) {
            withYear = title + " " + year;
        }
        return Slugs.suggest(title, withYear, eventRepository::existsBySlug);
    }

    /** Adds an event as a draft. Two people taking the same slug at once: see DashboardChurchService. */
    @Transactional
    public DashboardEventResponse create(UUID actorId, EventRequest request) {
        Map<String, EventTranslationDto> texts = textsByLanguage(request);
        String title = requireDefaultTitle(texts);
        Map<String, Language> languages = Languages.findEach(languageRepository, texts.keySet());
        Church church = findChurch(request, null);
        Country country = findCountry(request.place());
        requireFreeSlug(request.slug(), null);

        Instant now = clock.instant();
        Event event = new Event(request.slug(), request.startDate(), actorId, now);
        applyFields(event, request, church, country);
        applyTranslations(event, texts, languages);

        eventRepository.save(event);
        activityLogRepository.save(ActivityLog.eventCreated(actorId, event.getId(), title, now));
        return toResponse(event, null);
    }

    /**
     * A new draft like this event on other days, e.g. next year's conference: its texts, times and place,
     * and a copy of its cover. The registration form isn't copied: last year's would take sign-ups
     * for the wrong event.
     */
    @Transactional
    public DashboardEventResponse duplicate(UUID actorId, UUID id, DuplicateEventRequest request) {
        Event original = eventRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event", id));
        // A past event keeps a church that went to the trash, but a new one can't take place there
        Church church = original.getChurch();
        if (church != null && churchRepository.findWithLockByIdAndDeletedAtIsNull(church.getId()).isEmpty()) {
            throw churchInTrash();
        }
        String title = original.titleOrSlug(displayLanguageResolver.defaultCode());
        int year = request.startDate().getYear();
        String slug = suggestSlug(title, year);
        if (slug == null) {
            // A title with no usable letter, e.g. in Chinese
            slug = suggestSlug(original.getSlug(), year);
        }

        Instant now = clock.instant();
        Event copy = new Event(slug, request.startDate(), actorId, now);
        copyFields(original, copy, request);
        eventRepository.save(copy);
        eventImageService.copyCover(id, copy, actorId, now);

        activityLogRepository.save(ActivityLog.eventCreated(actorId, copy.getId(), title, now));
        return toResponse(copy, eventImageService.findCover(copy.getId()));
    }

    /**
     * Saves the whole form: a text left empty is deleted. Saving without changing anything keeps the
     * date and logs nothing. If another person saved it since this form was opened, a 409 EVENT_CHANGED.
     */
    @Transactional
    public DashboardEventResponse update(UUID actorId, UUID id, EventRequest request) {
        Event event = findToChange(id);
        Map<String, EventTranslationDto> texts = textsByLanguage(request);
        boolean unchanged = hasSameFields(event, request) && hasSameTexts(event, texts);
        // An old form that says the same undoes nothing: it may be the same save sent twice
        boolean outdated = request.version() == null || request.version() != event.getVersion();
        if (outdated && !unchanged) {
            throw new ConflictException("The event has changed since this form was opened", "EVENT_CHANGED");
        }

        // Every check runs before the first change, which the next query would already write
        String title = requireDefaultTitle(texts);
        Map<String, Language> languages = Languages.findEach(languageRepository, texts.keySet());
        Church church = findChurch(request, event.getChurch());
        Country country = findCountry(request.place());
        requireFreeSlug(request.slug(), id);

        if (unchanged) {
            return toResponse(event, eventImageService.findCover(id));
        }

        Instant now = clock.instant();
        event.setSlug(request.slug());
        applyFields(event, request, church, country);
        applyTranslations(event, texts, languages);
        event.setUpdatedBy(actorId);
        event.setUpdatedAt(now);
        event.nextVersion();

        activityLogRepository.save(ActivityLog.eventUpdated(actorId, id, title, now));
        return toResponse(event, eventImageService.findCover(id));
    }

    /**
     * Puts the event on the website, or takes it off. It doesn't move the version, so a form open
     * meanwhile can still be saved. Asking for what it already is changes and logs nothing.
     */
    @Transactional
    public void setPublished(UUID actorId, UUID id, boolean published) {
        Event event = findToChange(id);
        if (event.isPublished() == published) {
            return;
        }

        event.setPublished(published);
        String title = event.titleOrSlug(displayLanguageResolver.defaultCode());
        if (published) {
            activityLogRepository.save(ActivityLog.eventPublished(actorId, id, title, clock.instant()));
        } else {
            activityLogRepository.save(ActivityLog.eventUnpublished(actorId, id, title, clock.instant()));
        }
    }

    /**
     * Takes the event off the website; an owner can restore it for 90 days. One already in the trash is
     * not found, so its 90 days never start again.
     */
    @Transactional
    public void moveToTrash(UUID actorId, UUID id) {
        Event event = findToChange(id);
        String title = event.titleOrSlug(displayLanguageResolver.defaultCode());
        Instant now = clock.instant();
        event.moveToTrash(actorId, now);
        activityLogRepository.save(ActivityLog.eventTrashed(actorId, id, title, now));
    }

    private Event findToChange(UUID id) {
        return eventRepository.findWithLockByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event", id));
    }

    // Language code -> its texts, without the languages left empty. At a church there is no city to
    // translate: the church has its own
    private static Map<String, EventTranslationDto> textsByLanguage(EventRequest request) {
        List<EventTranslationDto> sent = request.translations();
        if (request.churchId() != null) {
            sent = sent.stream().map(EventTranslationDto::withoutCity).toList();
        }
        return Translations.sentByLanguage(sent, EventTranslationDto::languageCode, EventTranslationDto::isEmpty);
    }

    // The title every other language falls back to, also used in the activity log
    private String requireDefaultTitle(Map<String, EventTranslationDto> texts) {
        String defaultLanguage = displayLanguageResolver.defaultCode();
        EventTranslationDto defaultTexts = texts.get(defaultLanguage);
        if (defaultTexts == null || defaultTexts.title() == null) {
            throw new BusinessValidationException(
                    "The event needs a title in the default language ('" + defaultLanguage + "')",
                    "EVENT_TITLE_REQUIRED");
        }
        return defaultTexts.title();
    }

    // A church in the trash can't be chosen, but an event already over keeps the one it had (`current`).
    // The church is locked, so nobody trashes it at the same moment (see DashboardChurchService.moveToTrash)
    private Church findChurch(EventRequest request, Church current) {
        UUID churchId = request.churchId();
        if (churchId == null) {
            return null;
        }
        Optional<Church> church = churchRepository.findWithLockByIdAndDeletedAtIsNull(churchId);
        if (church.isPresent()) {
            return church.get();
        }
        if (current == null || !current.getId().equals(churchId)) {
            throw new BusinessValidationException("Unknown church: '" + churchId + "'", "UNKNOWN_CHURCH");
        }

        LocalDate lastDay = request.endDate();
        if (lastDay == null) {
            lastDay = request.startDate();
        }
        if (!eventDays.isOver(lastDay)) {
            throw churchInTrash();
        }
        return current;
    }

    private static ConflictException churchInTrash() {
        return new ConflictException("The event's church is in the trash: restore it first", "EVENT_CHURCH_IN_TRASH");
    }

    private Country findCountry(EventPlaceDto place) {
        if (place == null) {
            return null;
        }
        return countryRepository.findById(place.countryCode())
                .orElseThrow(() -> new BusinessValidationException(
                        "Unknown country: '" + place.countryCode() + "'", "UNKNOWN_COUNTRY"));
    }

    // ownId is the event being edited, which may keep its slug; null when creating
    private void requireFreeSlug(String slug, UUID ownId) {
        Optional<Event> found = eventRepository.findBySlug(slug);
        if (found.isEmpty() || found.get().getId().equals(ownId)) {
            return;
        }
        if (found.get().isInTrash()) {
            throw new ConflictException("An event in the trash uses this slug: restore it or pick another slug",
                    "EVENT_SLUG_IN_TRASH");
        }
        throw new ConflictException("Another event already uses this slug", "EVENT_SLUG_TAKEN");
    }

    private static boolean hasSameFields(Event event, EventRequest request) {
        return event.getSlug().equals(request.slug())
                && event.getStartDate().equals(request.startDate())
                && Objects.equals(event.getEndDate(), request.endDate())
                && Objects.equals(event.getStartTime(), request.startTime())
                && Objects.equals(event.getEndTime(), request.endTime())
                && hasSamePlace(event, request)
                && event.getRegistration() == request.registration()
                && Objects.equals(event.getRegistrationUrl(), request.registrationUrl());
    }

    private static boolean hasSamePlace(Event event, EventRequest request) {
        Church church = event.getChurch();
        EventPlaceDto place = request.place();
        if (church != null || place == null) {
            return church != null && church.getId().equals(request.churchId());
        }
        return Objects.equals(event.getVenue(), place.venue())
                && Objects.equals(event.getAddress(), place.address())
                && event.getCity().equals(place.city())
                && event.getCountry().getCode().equals(place.countryCode())
                && Numbers.isSame(event.getLatitude(), place.latitude())
                && Numbers.isSame(event.getLongitude(), place.longitude());
    }

    private static boolean hasSameTexts(Event event, Map<String, EventTranslationDto> texts) {
        if (event.getTranslations().size() != texts.size()) {
            return false;
        }
        for (EventTranslation stored : event.getTranslations()) {
            if (!toDto(stored).equals(texts.get(stored.getLanguage().getCode()))) {
                return false;
            }
        }
        return true;
    }

    /** The form's fields except the slug and the texts. Exactly one of church and country is set. */
    private static void applyFields(Event event, EventRequest request, Church church, Country country) {
        event.setDates(request.startDate(), request.endDate(), request.startTime(), request.endTime());
        event.setRegistration(request.registration(), request.registrationUrl());
        if (church != null) {
            event.setChurch(church);
        } else {
            EventPlaceDto place = request.place();
            event.setOwnPlace(country, place.city(), place.venue(), place.address());
            event.setPosition(place.latitude(), place.longitude());
        }
    }

    /** Everything but the slug and the cover, on the new days. */
    private static void copyFields(Event original, Event copy, DuplicateEventRequest request) {
        copy.setDates(request.startDate(), request.endDate(), original.getStartTime(), original.getEndTime());
        LocalTime endTime = copy.getEndTime();
        // From Friday at 20:00 to Sunday at 13:00, now in one day: that end no longer makes sense
        if (copy.getEndDate() == null && endTime != null && !endTime.isAfter(copy.getStartTime())) {
            copy.setDates(request.startDate(), null, original.getStartTime(), null);
        }

        if (original.getChurch() != null) {
            copy.setChurch(original.getChurch());
        } else {
            copy.setOwnPlace(original.getCountry(), original.getCity(), original.getVenue(), original.getAddress());
            copy.setPosition(original.getLatitude(), original.getLongitude());
        }

        if (original.getRegistration() == RegistrationStatus.NOT_NEEDED) {
            copy.setRegistration(RegistrationStatus.NOT_NEEDED, null);
        } else {
            copy.setRegistration(RegistrationStatus.COMING_SOON, null);
        }

        for (EventTranslation texts : original.getTranslations()) {
            copy.getTranslations().add(new EventTranslation(copy, texts.getLanguage(), texts.getTitle(),
                    texts.getSummary(), texts.getDescription(), texts.getCity()));
        }
    }

    // Edits the existing rows instead of replacing them all: Hibernate inserts before it deletes, so a
    // new "en" row would clash with the old one (one row per event and language)
    private static void applyTranslations(Event event, Map<String, EventTranslationDto> texts,
                                          Map<String, Language> languages) {
        event.getTranslations().removeIf(stored -> !texts.containsKey(stored.getLanguage().getCode()));

        for (EventTranslationDto sent : texts.values()) {
            EventTranslation stored = findTranslation(event, sent.languageCode());
            if (stored == null) {
                event.getTranslations().add(new EventTranslation(event, languages.get(sent.languageCode()),
                        sent.title(), sent.summary(), sent.description(), sent.city()));
            } else {
                stored.setTexts(sent.title(), sent.summary(), sent.description(), sent.city());
            }
        }
    }

    private static EventTranslation findTranslation(Event event, String languageCode) {
        for (EventTranslation translation : event.getTranslations()) {
            if (translation.getLanguage().getCode().equals(languageCode)) {
                return translation;
            }
        }
        return null;
    }

    private DashboardEventSummaryResponse toSummary(Event event, String language, String fallback,
                                                    Map<String, String> countryNames) {
        UUID churchId = null;
        String churchName = null;
        String city = event.cityIn(language);
        Country country = event.getCountry();
        Church church = event.getChurch();
        if (church != null) {
            churchId = church.getId();
            churchName = Translations.pick(church.getTranslations(), language, fallback, ChurchTranslation::getName);
            city = church.cityIn(language);
            country = church.getCountry();
        }
        CountryResponse countryResponse = CountryNameService.toResponse(country.getCode(), countryNames);
        return new DashboardEventSummaryResponse(
                event.getId(),
                event.getSlug(),
                Translations.pick(event.getTranslations(), language, fallback, EventTranslation::getTitle),
                event.isPublished(),
                eventDays.isOver(event),
                event.getStartDate(),
                event.getEndDate(),
                churchId,
                churchName,
                city,
                countryResponse,
                event.getRegistration(),
                event.getUpdatedAt());
    }

    private DashboardEventResponse toResponse(Event event, DashboardImageResponse cover) {
        UUID churchId = null;
        EventPlaceDto place = null;
        if (event.getChurch() != null) {
            churchId = event.getChurch().getId();
        } else {
            place = new EventPlaceDto(event.getVenue(), event.getAddress(), event.getCity(),
                    event.getCountry().getCode(), event.getLatitude(), event.getLongitude());
        }

        List<EventTranslationDto> translations = new ArrayList<>();
        for (EventTranslation stored : Translations.defaultFirst(event.getTranslations(), displayLanguageResolver.defaultCode())) {
            translations.add(toDto(stored));
        }
        return new DashboardEventResponse(
                event.getId(),
                event.isPublished(),
                event.getSlug(),
                event.getStartDate(),
                event.getEndDate(),
                event.getStartTime(),
                event.getEndTime(),
                churchId,
                place,
                event.getRegistration(),
                event.getRegistrationUrl(),
                translations,
                cover,
                event.getCreatedAt(),
                event.getUpdatedAt(),
                event.getVersion());
    }

    private static EventTranslationDto toDto(EventTranslation stored) {
        return new EventTranslationDto(stored.getLanguage().getCode(), stored.getTitle(), stored.getSummary(),
                stored.getDescription(), stored.getCity());
    }
}
