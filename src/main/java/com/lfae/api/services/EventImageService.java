package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.CoverUploadRequest;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.ImageUpdateRequest;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventImage;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageKind;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.EventImageRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.utils.Webp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * An event's cover as the dashboard manages it, with the rules of a church's cover. Each change writes
 * one "edited the event" line in the activity log and leaves the form's version as it is.
 */
@Service
@Transactional(readOnly = true)
public class EventImageService {
    private static final String FOLDER = "events";

    private final EventRepository eventRepository;
    private final EventImageRepository eventImageRepository;
    private final ActivityLogRepository activityLogRepository;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final ImageService imageService;
    private final Clock clock;

    public EventImageService(EventRepository eventRepository,
                             EventImageRepository eventImageRepository,
                             ActivityLogRepository activityLogRepository,
                             DisplayLanguageResolver displayLanguageResolver,
                             ImageService imageService,
                             Clock clock) {
        this.eventRepository = eventRepository;
        this.eventImageRepository = eventImageRepository;
        this.activityLogRepository = activityLogRepository;
        this.displayLanguageResolver = displayLanguageResolver;
        this.imageService = imageService;
        this.clock = clock;
    }

    /** The event's cover, every text as stored; null when it has none. */
    public DashboardImageResponse findCover(UUID eventId) {
        return eventImageRepository.findByEvent_Id(eventId)
                .map(link -> imageService.toResponse(link.getImage()))
                .orElse(null);
    }

    /**
     * Gives the event its cover, replacing the one it had (whose file is deleted after the commit).
     *
     * @param file the WebP the dashboard made in the browser
     */
    @Transactional
    public DashboardImageResponse upload(UUID actorId, UUID eventId, CoverUploadRequest request, byte[] file) {
        Event event = findToChange(eventId);

        // Every check runs before the first change, so a refused upload leaves the old cover
        ImageService.CheckedTexts texts = imageService.checkTexts(request.translations(), ImageKind.COVER);
        Webp.Info info = ImageService.checkFile(file, ImageKind.COVER);
        Optional<EventImage> oldCover = eventImageRepository.findByEvent_Id(eventId);

        Instant now = clock.instant();
        Image image = imageService.save(FOLDER, file, info, texts, request.framing(), actorId, now);
        if (oldCover.isPresent()) {
            remove(oldCover.get());
            // Hibernate inserts before it deletes, and the table allows one cover per event: delete it now
            eventImageRepository.flush();
        }
        eventImageRepository.save(new EventImage(event, image));

        markEdited(actorId, event, now);
        return imageService.toResponse(image);
    }

    /** Saves the cover's texts and, if it comes, its framing. Saving them unchanged logs nothing. */
    @Transactional
    public DashboardImageResponse update(UUID actorId, UUID eventId, UUID imageId, ImageUpdateRequest request) {
        Event event = findToChange(eventId);
        Image image = findLink(eventId, imageId).getImage();
        ImageService.CheckedTexts texts = imageService.checkTexts(request.translations(), ImageKind.COVER);

        if (imageService.update(image, texts, request.framing())) {
            markEdited(actorId, event, clock.instant());
        }
        return imageService.toResponse(image);
    }

    /** Leaves the event without a cover; the file goes after the commit. */
    @Transactional
    public void delete(UUID actorId, UUID eventId, UUID imageId) {
        Event event = findToChange(eventId);
        remove(findLink(eventId, imageId));
        markEdited(actorId, event, clock.instant());
    }

    /**
     * Gives a duplicated event its own copy of the original's cover, if it has one. Logs nothing: creating
     * the event writes its own line.
     */
    @Transactional
    public void copyCover(UUID originalId, Event copy, UUID actorId, Instant now) {
        eventImageRepository.findByEvent_Id(originalId)
                .flatMap(link -> imageService.copy(FOLDER, link.getImage(), actorId, now))
                .ifPresent(image -> eventImageRepository.save(new EventImage(copy, image)));
    }

    /**
     * Deletes the cover of an event being deleted for good: the rows now, the file after the commit. Logs
     * nothing: the purge writes its own line.
     */
    @Transactional
    public void deleteCoverOf(UUID eventId) {
        eventImageRepository.findByEvent_Id(eventId).ifPresent(this::remove);
        // event_images won't let the event go while a row points to it: delete it in the database first
        eventImageRepository.flush();
    }

    // Locked, so two covers uploaded at the same moment replace each other instead of clashing
    private Event findToChange(UUID eventId) {
        return eventRepository.findWithLockByIdAndDeletedAtIsNull(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", eventId));
    }

    // Asking for the photo by its id: if someone replaced it meanwhile, its texts never end up on the new one
    private EventImage findLink(UUID eventId, UUID imageId) {
        return eventImageRepository.findByEvent_Id(eventId)
                .filter(link -> link.getImageId().equals(imageId))
                .orElseThrow(() -> new ResourceNotFoundException("Image", imageId));
    }

    private void remove(EventImage link) {
        eventImageRepository.delete(link);
        imageService.delete(link.getImage());
    }

    private void markEdited(UUID actorId, Event event, Instant now) {
        event.setUpdatedBy(actorId);
        event.setUpdatedAt(now);
        String title = event.titleOrSlug(displayLanguageResolver.defaultCode());
        activityLogRepository.save(ActivityLog.eventUpdated(actorId, event.getId(), title, now));
    }
}
