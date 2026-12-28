package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.TrashedChurchResponse;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.Consent;
import com.lfae.api.models.entities.Event;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ConsentRepository;
import com.lfae.api.repositories.EventRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.utils.Translations;
import com.lfae.api.utils.Trash;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** The churches' trash, owners only (rules in SecurityConfig): see it, restore and delete for good. */
@Service
@Transactional(readOnly = true)
public class ChurchTrashService {

    private final ChurchRepository churchRepository;
    private final UserRepository userRepository;
    private final CountryNameService countryNameService;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final ConsentRepository consentRepository;
    private final EventRepository eventRepository;
    private final ActivityLogRepository activityLogRepository;
    private final ChurchImageService churchImageService;
    private final Clock clock;

    public ChurchTrashService(ChurchRepository churchRepository,
                              UserRepository userRepository,
                              CountryNameService countryNameService,
                              DisplayLanguageResolver displayLanguageResolver,
                              ConsentRepository consentRepository,
                              EventRepository eventRepository,
                              ActivityLogRepository activityLogRepository,
                              ChurchImageService churchImageService,
                              Clock clock) {
        this.churchRepository = churchRepository;
        this.userRepository = userRepository;
        this.countryNameService = countryNameService;
        this.displayLanguageResolver = displayLanguageResolver;
        this.consentRepository = consentRepository;
        this.eventRepository = eventRepository;
        this.activityLogRepository = activityLogRepository;
        this.churchImageService = churchImageService;
        this.clock = clock;
    }

    /**
     * Every church in the trash, in the dashboard's language (any existing one), the next to be
     * deleted first.
     */
    public List<TrashedChurchResponse> findAll(String lang) {
        String language = displayLanguageResolver.resolveForDashboard(lang);
        String fallback = displayLanguageResolver.defaultCode();
        Map<String, String> countryNames = countryNameService.namesIn(language, fallback);

        List<Church> trashed = churchRepository.findByDeletedAtIsNotNull();
        Map<UUID, String> userNames = Trash.namesOfWho(userRepository,
                trashed.stream().map(Church::getDeletedBy).collect(Collectors.toSet()));

        List<TrashedChurchResponse> result = new ArrayList<>();
        for (Church church : trashed) {
            String name = Translations.pick(church.getTranslations(), language, fallback, ChurchTranslation::getName);
            if (name == null) {
                name = church.getCity();
            }
            result.add(new TrashedChurchResponse(
                    church.getId(),
                    church.getSlug(),
                    name,
                    church.getCity(),
                    CountryNameService.toResponse(church.getCountry().getCode(), countryNames),
                    church.getDeletedAt(),
                    userNames.get(church.getDeletedBy()),
                    Trash.purgeAt(church.getDeletedAt())));
        }
        result.sort(Comparator.comparing(TrashedChurchResponse::purgeAt));
        return result;
    }

    /** Puts the church back on the website as it was; it kept its slug, so it never clashes. */
    @Transactional
    public void restore(UUID actorId, UUID id) {
        Church church = findInTrash(id);
        church.restore();
        String name = church.nameOrCity(displayLanguageResolver.defaultCode());
        activityLogRepository.save(ActivityLog.churchRestored(actorId, id, name, clock.instant()));
    }

    /** Deletes a church in the trash for good, by an owner. Its consents stay, as proof. */
    @Transactional
    public void purge(UUID actorId, UUID id) {
        purge(actorId, findInTrash(id));
    }

    /**
     * Deletes the church with its texts, meetings and photos (their files after the commit); its
     * consents keep its name and end, and its past events keep its place. Also used by the housekeeping,
     * with a null actorId.
     */
    @Transactional
    public void purge(UUID actorId, Church church) {
        UUID id = church.getId();
        String name = church.nameOrCity(displayLanguageResolver.defaultCode());
        Instant now = clock.instant();

        for (Consent consent : consentRepository.findByChurch_Id(id)) {
            consent.keepAfterChurchPurge(name, now);
        }
        for (Event event : eventRepository.findByChurch_Id(id)) {
            keepPlace(event, church);
        }
        // The consents must be saved before the church goes: the table then empties their church_id
        consentRepository.flush();
        churchImageService.deleteAllOf(id);

        churchRepository.delete(church);
        activityLogRepository.save(ActivityLog.churchPurged(actorId, id, name, now));
    }

    // Its past events (those in the trash too) take the church's place as their own, the city in each language
    // included. No activity line, but a form open meanwhile is outdated: it still points to the church
    private void keepPlace(Event event, Church church) {
        String name = Translations.in(church.getTranslations(), displayLanguageResolver.defaultCode(), ChurchTranslation::getName);
        event.setOwnPlace(church.getCountry(), church.getCity(), name, church.getAddress());
        event.setPosition(church.getLatitude(), church.getLongitude());
        for (ChurchTranslation texts : church.getTranslations()) {
            if (texts.getCity() != null) {
                event.translateCity(texts.getLanguage(), texts.getCity());
            }
        }
        event.nextVersion();
    }

    // A church outside the trash isn't found here: it must be trashed first
    private Church findInTrash(UUID id) {
        return churchRepository.findById(id)
                .filter(Church::isInTrash)
                .orElseThrow(() -> new ResourceNotFoundException("Church in the trash", id));
    }
}
