package com.lfae.api.services;

import com.lfae.api.models.dto.TrashedChurchResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.utils.Translations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public ChurchTrashService(ChurchRepository churchRepository,
                              UserRepository userRepository,
                              CountryNameService countryNameService,
                              DisplayLanguageResolver displayLanguageResolver) {
        this.churchRepository = churchRepository;
        this.userRepository = userRepository;
        this.countryNameService = countryNameService;
        this.displayLanguageResolver = displayLanguageResolver;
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
