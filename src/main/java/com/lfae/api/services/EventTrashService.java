package com.lfae.api.services;

import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.TrashedEventResponse;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.utils.Translations;
import com.lfae.api.utils.Trash;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** The events' trash, owners only (rules in SecurityConfig): see it, restore and delete for good. */
@Service
@Transactional(readOnly = true)
public class EventTrashService {
    private final EventRepository eventRepository;
    private final ChurchRepository churchRepository;
    private final UserRepository userRepository;
    private final ActivityLogRepository activityLogRepository;
    private final EventImageService eventImageService;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final EventDays eventDays;
    private final Clock clock;

    public EventTrashService(EventRepository eventRepository,
                             ChurchRepository churchRepository,
                             UserRepository userRepository,
                             ActivityLogRepository activityLogRepository,
                             EventImageService eventImageService,
                             DisplayLanguageResolver displayLanguageResolver,
                             EventDays eventDays,
                             Clock clock) {
        this.eventRepository = eventRepository;
        this.churchRepository = churchRepository;
        this.userRepository = userRepository;
        this.activityLogRepository = activityLogRepository;
        this.eventImageService = eventImageService;
        this.displayLanguageResolver = displayLanguageResolver;
        this.eventDays = eventDays;
        this.clock = clock;
    }

    /** Every event in the trash, in the dashboard's language, the next to be deleted first. */
    public List<TrashedEventResponse> findAll(String lang) {
        String language = displayLanguageResolver.resolveForDashboard(lang);
        String fallback = displayLanguageResolver.defaultCode();
        List<Event> trashed = eventRepository.findByDeletedAtIsNotNull();
        Map<UUID, String> userNames = Trash.namesOfWho(userRepository,
                trashed.stream().map(Event::getDeletedBy).collect(Collectors.toSet()));

        List<TrashedEventResponse> result = new ArrayList<>();
        for (Event event : trashed) {
            String title = Translations.pick(event.getTranslations(), language, fallback, EventTranslation::getTitle);
            if (title == null) {
                title = event.getSlug();
            }
            result.add(new TrashedEventResponse(
                    event.getId(),
                    event.getSlug(),
                    title,
                    event.getStartDate(),
                    event.getEndDate(),
                    event.getDeletedAt(),
                    userNames.get(event.getDeletedBy()),
                    Trash.purgeAt(event.getDeletedAt())));
        }
        result.sort(Comparator.comparing(TrashedEventResponse::purgeAt));
        return result;
    }

    /**
     * Puts the event back as it was, on the website too if it was published. One still to come whose
     * church went to the trash meanwhile is a 409: the church must be restored first.
     */
    @Transactional
    public void restore(UUID actorId, UUID id) {
        Event event = findInTrash(id);
        if (event.getChurch() != null && !eventDays.isOver(event)) {
            requireOutsideTrash(event.getChurch());
        }

        event.restore();
        String title = event.titleOrSlug(displayLanguageResolver.defaultCode());
        activityLogRepository.save(ActivityLog.eventRestored(actorId, id, title, clock.instant()));
    }

    /** Deletes an event in the trash for good, by an owner. */
    @Transactional
    public void purge(UUID actorId, UUID id) {
        purge(actorId, findInTrash(id));
    }

    /** Deletes the event with its texts and its cover. Also used by the housekeeping, with a null actorId. */
    @Transactional
    public void purge(UUID actorId, Event event) {
        String title = event.titleOrSlug(displayLanguageResolver.defaultCode());
        eventImageService.deleteCoverOf(event.getId());
        eventRepository.delete(event);
        activityLogRepository.save(ActivityLog.eventPurged(actorId, event.getId(), title, clock.instant()));
    }

    // Locked, so nobody trashes the church at the same moment (see DashboardChurchService.moveToTrash)
    private void requireOutsideTrash(Church church) {
        if (churchRepository.findWithLockByIdAndDeletedAtIsNull(church.getId()).isEmpty()) {
            throw new ConflictException("The event's church is in the trash: restore it first", "EVENT_CHURCH_IN_TRASH");
        }
    }

    // An event outside the trash isn't found here: it must be trashed first
    private Event findInTrash(UUID id) {
        return eventRepository.findById(id)
                .filter(Event::isInTrash)
                .orElseThrow(() -> new ResourceNotFoundException("Event in the trash", id));
    }
}
