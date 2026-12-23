package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchReferenceResponse;
import com.lfae.api.models.dto.MeetingTypeRequest;
import com.lfae.api.models.dto.MeetingTypeResponse;
import com.lfae.api.models.dto.MeetingTypeSummaryResponse;
import com.lfae.api.models.dto.MeetingTypeTranslationRequest;
import com.lfae.api.models.dto.MeetingTypeTranslationResponse;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchMeeting;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.MeetingType;
import com.lfae.api.models.entities.MeetingTypeTranslation;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.repositories.MeetingTypeRepository;
import com.lfae.api.repositories.MeetingTypeUsage;
import com.lfae.api.utils.Languages;
import com.lfae.api.utils.Translations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The meeting types catalog, shared by every church. Owners and editors create types; only owners
 * rename them (SecurityConfig decides who calls what).
 */
@Service
@Transactional(readOnly = true)
public class MeetingTypeService {

    private final MeetingTypeRepository meetingTypeRepository;
    private final LanguageRepository languageRepository;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final ActivityLogRepository activityLogRepository;
    private final Clock clock;

    public MeetingTypeService(MeetingTypeRepository meetingTypeRepository,
                              LanguageRepository languageRepository,
                              DisplayLanguageResolver displayLanguageResolver,
                              ActivityLogRepository activityLogRepository,
                              Clock clock) {
        this.meetingTypeRepository = meetingTypeRepository;
        this.languageRepository = languageRepository;
        this.displayLanguageResolver = displayLanguageResolver;
        this.activityLogRepository = activityLogRepository;
        this.clock = clock;
    }

    /** Every type in the dashboard's language (any existing one), falling back to the default, sorted by name. */
    public List<MeetingTypeSummaryResponse> findAll(String lang) {
        String language = displayLanguageResolver.resolveForDashboard(lang);
        String fallback = displayLanguageResolver.defaultCode();

        Map<UUID, Long> churchCounts = new HashMap<>();
        for (MeetingTypeUsage usage : meetingTypeRepository.countChurchesPerType()) {
            churchCounts.put(usage.meetingTypeId(), usage.churchCount());
        }

        List<MeetingTypeSummaryResponse> result = new ArrayList<>();
        for (MeetingType type : meetingTypeRepository.findAll()) {
            String name = Translations.pick(type.getTranslations(), language, fallback, MeetingTypeTranslation::getName);
            long churchCount = churchCounts.getOrDefault(type.getId(), 0L);
            result.add(new MeetingTypeSummaryResponse(type.getId(), name, churchCount));
        }

        // A Collator sorts "Ávila" next to "Avilés", not after "Zaragoza"
        Collator collator = Collator.getInstance(Locale.forLanguageTag(language));
        result.sort(Comparator.comparing(MeetingTypeSummaryResponse::name, collator));
        return result;
    }

    /** One type with every name as stored, and the churches using it. */
    public MeetingTypeResponse findById(UUID id) {
        return toResponse(findType(id));
    }

    /** Adds a type to the catalog, usable at once in every church's form. */
    @Transactional
    public MeetingTypeResponse create(UUID actorId, MeetingTypeRequest request) {
        Map<String, String> names = namesByLanguage(request);
        String name = requireDefaultName(names);
        Map<String, Language> languages = Languages.findEach(languageRepository, names.keySet());
        requireFreeNames(names, null);

        MeetingType type = new MeetingType();
        applyNames(type, names, languages);
        meetingTypeRepository.save(type);

        Instant now = clock.instant();
        activityLogRepository.save(ActivityLog.meetingTypeCreated(actorId, type.getId(), name, now));
        return toResponse(type);
    }

    /**
     * Saves every name: a language left empty is deleted. Saving without changes logs nothing.
     * Every church using the type shows the new names at once.
     */
    @Transactional
    public MeetingTypeResponse update(UUID actorId, UUID id, MeetingTypeRequest request) {
        MeetingType type = findType(id);

        // Every check runs before the first change, as in DashboardChurchService.update
        Map<String, String> names = namesByLanguage(request);
        String name = requireDefaultName(names);
        Map<String, Language> languages = Languages.findEach(languageRepository, names.keySet());
        requireFreeNames(names, id);

        if (hasSameNames(type, names)) {
            return toResponse(type);
        }
        applyNames(type, names, languages);

        Instant now = clock.instant();
        activityLogRepository.save(ActivityLog.meetingTypeUpdated(actorId, id, name, now));
        return toResponse(type);
    }

    /**
     * Moves every meeting of a type to another one, then deletes the first type. A church that already
     * has the same meeting with the other type keeps only that one.
     */
    @Transactional
    public void replace(UUID actorId, UUID id, UUID replacementId) {
        MeetingType replaced = findType(id);
        if (id.equals(replacementId)) {
            throw new BusinessValidationException(
                    "A meeting type can't be replaced by itself", "SAME_MEETING_TYPE");
        }
        MeetingType replacement = meetingTypeRepository.findById(replacementId)
                .orElseThrow(() -> new BusinessValidationException(
                        "Unknown meeting type: " + replacementId, "UNKNOWN_MEETING_TYPE"));
        String name = nameInDefaultLanguage(replaced);

        for (ChurchMeeting meeting : meetingTypeRepository.findMeetingsOfType(id)) {
            Church church = meeting.getChurch();
            if (hasMeeting(church, replacement, meeting)) {
                church.getMeetings().remove(meeting);
            } else {
                meeting.setMeetingType(replacement);
            }
        }
        // The meetings must be moved in the database before the type goes: the table refuses to delete
        // a type that still has meetings
        meetingTypeRepository.flush();

        deleteAndLog(actorId, replaced, name);
    }

    /** Deletes a type nobody uses; one in use is a 409: replace it with another type instead. */
    @Transactional
    public void delete(UUID actorId, UUID id) {
        MeetingType type = findType(id);
        long churchCount = meetingTypeRepository.countChurchesUsing(id);
        if (churchCount > 0) {
            throw new ConflictException(
                    "This meeting type is used by " + churchCount + " church(es): replace it with another type",
                    "MEETING_TYPE_IN_USE");
        }
        deleteAndLog(actorId, type, nameInDefaultLanguage(type));
    }

    private void deleteAndLog(UUID actorId, MeetingType type, String name) {
        UUID id = type.getId();
        meetingTypeRepository.delete(type);
        activityLogRepository.save(ActivityLog.meetingTypeDeleted(actorId, id, name, clock.instant()));
    }

    // Whether the church already has this meeting's day and time with the other type
    private static boolean hasMeeting(Church church, MeetingType type, ChurchMeeting meeting) {
        for (ChurchMeeting other : church.getMeetings()) {
            boolean same = other.getMeetingType().getId().equals(type.getId())
                    && other.getWeekday() == meeting.getWeekday()
                    && other.getStartTime().equals(meeting.getStartTime());
            if (same) {
                return true;
            }
        }
        return false;
    }

    // A type saved before the default language changed may lack it, and the log needs a name: any other then
    private String nameInDefaultLanguage(MeetingType type) {
        String defaultLanguage = displayLanguageResolver.defaultCode();
        String name = Translations.in(type.getTranslations(), defaultLanguage, MeetingTypeTranslation::getName);
        if (name == null) {
            return type.getTranslations().getFirst().getName();
        }
        return name;
    }

    private MeetingType findType(UUID id) {
        return meetingTypeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting type", id));
    }

    // Language code -> name, without the languages the form left empty
    private static Map<String, String> namesByLanguage(MeetingTypeRequest request) {
        Map<String, String> names = new LinkedHashMap<>();
        for (MeetingTypeTranslationRequest translation : request.translations()) {
            if (translation.name() == null) {
                continue;
            }
            String code = translation.languageCode();
            if (names.containsKey(code)) {
                throw new BusinessValidationException(
                        "The language '" + code + "' is sent twice", "DUPLICATE_LANGUAGE");
            }
            names.put(code, translation.name());
        }
        return names;
    }

    // The name every other language falls back to, also used in the activity log
    private String requireDefaultName(Map<String, String> names) {
        String defaultLanguage = displayLanguageResolver.defaultCode();
        String name = names.get(defaultLanguage);
        if (name == null) {
            throw new BusinessValidationException(
                    "The meeting type needs a name in the default language ('" + defaultLanguage + "')",
                    "MEETING_TYPE_NAME_REQUIRED");
        }
        return name;
    }

    // No other type may use any of these names, in any language: one type may repeat a name across its
    // own languages ("Culto" in Spanish and Portuguese). ownId is the type being edited; null when creating
    private void requireFreeNames(Map<String, String> names, UUID ownId) {
        for (String name : names.values()) {
            for (UUID otherId : meetingTypeRepository.findIdsByName(name)) {
                if (!otherId.equals(ownId)) {
                    throw new ConflictException(
                            "Another meeting type is already called '" + name + "'", "MEETING_TYPE_NAME_TAKEN");
                }
            }
        }
    }

    private static boolean hasSameNames(MeetingType type, Map<String, String> names) {
        if (type.getTranslations().size() != names.size()) {
            return false;
        }
        for (MeetingTypeTranslation stored : type.getTranslations()) {
            String sent = names.get(stored.getLanguage().getCode());
            if (!stored.getName().equals(sent)) {
                return false;
            }
        }
        return true;
    }

    // Edits the existing rows instead of replacing them all: Hibernate inserts before it deletes, so a
    // new "en" row would clash with the old one (one row per type and language)
    private static void applyNames(MeetingType type, Map<String, String> names, Map<String, Language> languages) {
        type.getTranslations().removeIf(stored -> !names.containsKey(stored.getLanguage().getCode()));

        for (Map.Entry<String, String> entry : names.entrySet()) {
            MeetingTypeTranslation stored = findTranslation(type, entry.getKey());
            if (stored == null) {
                Language language = languages.get(entry.getKey());
                type.getTranslations().add(new MeetingTypeTranslation(type, language, entry.getValue()));
            } else {
                stored.setName(entry.getValue());
            }
        }
    }

    private static MeetingTypeTranslation findTranslation(MeetingType type, String languageCode) {
        for (MeetingTypeTranslation translation : type.getTranslations()) {
            if (translation.getLanguage().getCode().equals(languageCode)) {
                return translation;
            }
        }
        return null;
    }

    private MeetingTypeResponse toResponse(MeetingType type) {
        String defaultLanguage = displayLanguageResolver.defaultCode();

        List<MeetingTypeTranslationResponse> translations = new ArrayList<>();
        for (MeetingTypeTranslation translation : Translations.defaultFirst(type.getTranslations(), defaultLanguage)) {
            translations.add(new MeetingTypeTranslationResponse(translation.getLanguage().getCode(), translation.getName()));
        }

        List<ChurchReferenceResponse> usedBy = new ArrayList<>();
        for (Church church : meetingTypeRepository.findChurchesUsing(type.getId())) {
            usedBy.add(new ChurchReferenceResponse(church.getId(), church.nameOrCity(defaultLanguage), church.getCity()));
        }
        Collator collator = Collator.getInstance(Locale.forLanguageTag(defaultLanguage));
        usedBy.sort(Comparator.comparing(ChurchReferenceResponse::name, collator));

        return new MeetingTypeResponse(type.getId(), translations, usedBy);
    }
}
