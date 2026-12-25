package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.TrashedChurchResponse;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.Consent;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ConsentRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.utils.Translations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The churches' trash, owners only (rules in SecurityConfig): see it, restore and delete for good. */
@Service
@Transactional(readOnly = true)
public class ChurchTrashService {

    /** How long a church stays in the trash before the weekly housekeeping deletes it for good. */
    public static final Duration TIME_IN_TRASH = Duration.ofDays(90);

    private final ChurchRepository churchRepository;
    private final UserRepository userRepository;
    private final CountryNameService countryNameService;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final ConsentRepository consentRepository;
    private final ActivityLogRepository activityLogRepository;
    private final ChurchImageService churchImageService;
    private final Clock clock;

    public ChurchTrashService(ChurchRepository churchRepository,
                              UserRepository userRepository,
                              CountryNameService countryNameService,
                              DisplayLanguageResolver displayLanguageResolver,
                              ConsentRepository consentRepository,
                              ActivityLogRepository activityLogRepository,
                              ChurchImageService churchImageService,
                              Clock clock) {
        this.churchRepository = churchRepository;
        this.userRepository = userRepository;
        this.countryNameService = countryNameService;
        this.displayLanguageResolver = displayLanguageResolver;
        this.consentRepository = consentRepository;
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
        Map<UUID, String> userNames = namesOfWhoTrashed(trashed);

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
                    purgeAt(church)));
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
     * consents keep its name and end. Also used by the housekeeping, with a null actorId.
     */
    @Transactional
    public void purge(UUID actorId, Church church) {
        UUID id = church.getId();
        String name = church.nameOrCity(displayLanguageResolver.defaultCode());
        Instant now = clock.instant();

        for (Consent consent : consentRepository.findByChurch_Id(id)) {
            consent.keepAfterChurchPurge(name, now);
        }
        // The consents must be saved before the church goes: the table then empties their church_id
        consentRepository.flush();
        churchImageService.deleteAllOf(id);

        churchRepository.delete(church);
        activityLogRepository.save(ActivityLog.churchPurged(actorId, id, name, now));
    }

    // A church outside the trash isn't found here: it must be trashed first
    private Church findInTrash(UUID id) {
        return churchRepository.findById(id)
                .filter(Church::isInTrash)
                .orElseThrow(() -> new ResourceNotFoundException("Church in the trash", id));
    }

    /** When the housekeeping deletes this church for good. */
    public static Instant purgeAt(Church church) {
        return church.getDeletedAt().plus(TIME_IN_TRASH);
    }

    // One query for every user who trashed something, not one per church
    private Map<UUID, String> namesOfWhoTrashed(List<Church> trashed) {
        Set<UUID> ids = new HashSet<>();
        for (Church church : trashed) {
            ids.add(church.getDeletedBy());
        }
        Map<UUID, String> names = new HashMap<>();
        for (User user : userRepository.findAllById(ids)) {
            names.put(user.getId(), user.getDisplayName());
        }
        return names;
    }
}
