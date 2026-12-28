package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchRequest;
import com.lfae.api.models.dto.ChurchTranslationRequest;
import com.lfae.api.models.dto.ChurchTranslationResponse;
import com.lfae.api.models.dto.DashboardChurchResponse;
import com.lfae.api.models.dto.DashboardChurchSummaryResponse;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.MeetingType;
import com.lfae.api.models.entities.Role;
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

import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The churches as the dashboard manages them. The list comes in the dashboard's language; the form
 * gets every translation exactly as stored, with no fallback.
 */
@Service
@Transactional(readOnly = true)
public class DashboardChurchService {

    private final ChurchRepository churchRepository;
    private final CountryNameService countryNameService;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final CountryRepository countryRepository;
    private final LanguageRepository languageRepository;
    private final ActivityLogRepository activityLogRepository;
    private final ChurchContactService churchContactService;
    private final ChurchMeetingService churchMeetingService;
    private final ChurchImageService churchImageService;
    private final EventRepository eventRepository;
    private final EventDays eventDays;
    private final Clock clock;

    public DashboardChurchService(ChurchRepository churchRepository,
                                  CountryNameService countryNameService,
                                  DisplayLanguageResolver displayLanguageResolver,
                                  CountryRepository countryRepository,
                                  LanguageRepository languageRepository,
                                  ActivityLogRepository activityLogRepository,
                                  ChurchContactService churchContactService,
                                  ChurchMeetingService churchMeetingService,
                                  ChurchImageService churchImageService,
                                  EventRepository eventRepository,
                                  EventDays eventDays,
                                  Clock clock) {
        this.churchRepository = churchRepository;
        this.countryNameService = countryNameService;
        this.displayLanguageResolver = displayLanguageResolver;
        this.countryRepository = countryRepository;
        this.languageRepository = languageRepository;
        this.activityLogRepository = activityLogRepository;
        this.churchContactService = churchContactService;
        this.churchMeetingService = churchMeetingService;
        this.churchImageService = churchImageService;
        this.eventRepository = eventRepository;
        this.eventDays = eventDays;
        this.clock = clock;
    }

    /**
     * Every church not in the trash, in the dashboard's language (any existing one, active or not),
     * sorted by country and then by city as the website does. The trash has its own list (part 7).
     */
    public List<DashboardChurchSummaryResponse> findAll(String lang) {
        String language = displayLanguageResolver.resolveForDashboard(lang);
        String fallback = displayLanguageResolver.defaultCode();
        Map<String, String> countryNames = countryNameService.namesIn(language, fallback);

        List<DashboardChurchSummaryResponse> result = new ArrayList<>();
        for (Church church : churchRepository.findByDeletedAtIsNull()) {
            String name = Translations.pick(church.getTranslations(), language, fallback, ChurchTranslation::getName);
            String countryCode = church.getCountry().getCode();
            result.add(new DashboardChurchSummaryResponse(
                    church.getId(),
                    church.getSlug(),
                    church.getType(),
                    name,
                    church.getCity(),
                    localizedCity(church, language),
                    CountryNameService.toResponse(countryCode, countryNames),
                    church.getUpdatedAt()));
        }

        // A Collator sorts "Ávila" next to "Avilés", not after "Zaragoza"
        Collator collator = Collator.getInstance(Locale.forLanguageTag(language));
        Comparator<DashboardChurchSummaryResponse> byCountry = Comparator.comparing(c -> c.country().name(), collator);
        Comparator<DashboardChurchSummaryResponse> byCity = Comparator.comparing(DashboardChurchSummaryResponse::city, collator);
        result.sort(byCountry.thenComparing(byCity));
        return result;
    }

    /**
     * One church for the form. A church in the trash is not found here: part 7 shows the trash.
     *
     * @param viewerRole contributors get the contact without its consent's note
     */
    public DashboardChurchResponse findById(UUID id, Role viewerRole) {
        boolean showConsentNote = viewerRole != Role.CONTRIBUTOR;
        return toResponse(findOutsideTrash(id), showConsentNote);
    }

    /**
     * A free slug for the form, from the city or the name ("madrid", "madrid-centro",
     * "madrid-centro-2"). Null when neither text gives a usable one.
     */
    public String suggestSlug(String city, String name) {
        return Slugs.suggest(city, name, churchRepository::existsBySlug);
    }

    /**
     * Adds a church, shown on the website at once. Two people taking the same slug at the same time
     * still hit the unique constraint: a 409 from GlobalExceptionHandler.
     */
    @Transactional
    public DashboardChurchResponse create(UUID actorId, ChurchRequest request) {
        Map<String, ChurchTranslationRequest> texts = textsByLanguage(request);
        String name = requireDefaultName(texts);
        Map<String, Language> languages = Languages.findEach(languageRepository, texts.keySet());
        Country country = findCountry(request.countryCode());
        requireFreeSlug(request.slug(), null);
        churchContactService.check(null, request.contact());
        Map<UUID, MeetingType> meetingTypes = churchMeetingService.findTypes(request.meetings());

        Instant now = clock.instant();
        Church church = new Church(request.type(), request.slug(), country, request.city(), actorId, now);
        church.setAddress(request.address());
        church.setPosition(request.latitude(), request.longitude());
        applyTranslations(church, texts, languages);
        churchMeetingService.apply(church, request.meetings(), meetingTypes);

        churchRepository.save(church);
        // After saving the church: its consent points to it
        churchContactService.apply(actorId, church, request.contact(), now);
        activityLogRepository.save(ActivityLog.churchCreated(actorId, church.getId(), name, now));
        return toResponse(church, true);
    }

    /**
     * Saves the whole form: a text left empty is deleted. Saving without changing anything keeps the
     * date and logs nothing. A church in the trash is not found: restore it first. If another person
     * saved it since this form was opened, a 409 CHURCH_CHANGED: this form would undo their changes.
     */
    @Transactional
    public DashboardChurchResponse update(UUID actorId, UUID id, ChurchRequest request) {
        Church church = churchRepository.findWithLockByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Church", id));
        Map<String, ChurchTranslationRequest> texts = textsByLanguage(request);
        boolean unchanged = hasSameFields(church, request)
                && hasSameTexts(church, texts)
                && churchContactService.isUnchanged(church, request.contact())
                && churchMeetingService.isUnchanged(church, request.meetings());
        // An old form that says the same as the church undoes nothing: it may be the same save sent
        // twice, because the first answer got lost
        boolean outdated = request.version() == null || request.version() != church.getVersion();
        if (outdated && !unchanged) {
            throw new ConflictException("The church has changed since this form was opened", "CHURCH_CHANGED");
        }

        // Every check runs before the first change: a changed church is flushed by the next query, and
        // a taken slug would then fail on the unique constraint instead of giving our 409
        String name = requireDefaultName(texts);
        Map<String, Language> languages = Languages.findEach(languageRepository, texts.keySet());
        Country country = findCountry(request.countryCode());
        requireFreeSlug(request.slug(), id);
        churchContactService.check(church, request.contact());
        Map<UUID, MeetingType> meetingTypes = churchMeetingService.findTypes(request.meetings());

        if (unchanged) {
            return toResponse(church, true);
        }

        Instant now = clock.instant();
        church.setType(request.type());
        church.setSlug(request.slug());
        church.setCountry(country);
        church.setCity(request.city());
        church.setAddress(request.address());
        church.setPosition(request.latitude(), request.longitude());
        applyTranslations(church, texts, languages);
        churchContactService.apply(actorId, church, request.contact(), now);
        churchMeetingService.apply(church, request.meetings(), meetingTypes);
        church.setUpdatedBy(actorId);
        church.setUpdatedAt(now);
        church.nextVersion();

        activityLogRepository.save(ActivityLog.churchUpdated(actorId, id, name, now));
        return toResponse(church, true);
    }

    /**
     * Takes the church off the website at once; it keeps its slug, its texts and everything else, so
     * it can be restored. A church already in the trash is not found, so its 90 days never start again.
     * One with events not over yet is a 409: they would lose their place. The church is locked, as in
     * every change that puts an event in it, so none can appear between this check and the commit.
     */
    @Transactional
    public void moveToTrash(UUID actorId, UUID id) {
        Church church = churchRepository.findWithLockByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Church", id));
        if (eventRepository.existsUpcomingAt(id, eventDays.today())) {
            throw new ConflictException("The church has events that aren't over yet", "CHURCH_HAS_EVENTS");
        }

        String name = church.nameOrCity(displayLanguageResolver.defaultCode());
        Instant now = clock.instant();
        church.moveToTrash(actorId, now);
        activityLogRepository.save(ActivityLog.churchTrashed(actorId, id, name, now));
    }

    private Church findOutsideTrash(UUID id) {
        return churchRepository.findById(id)
                .filter(found -> !found.isInTrash())
                .orElseThrow(() -> new ResourceNotFoundException("Church", id));
    }

    // Language code -> its texts, without the languages the form left empty
    private static Map<String, ChurchTranslationRequest> textsByLanguage(ChurchRequest request) {
        return Translations.sentByLanguage(request.translations(), ChurchTranslationRequest::languageCode,
                ChurchTranslationRequest::isEmpty);
    }

    // The name every other language falls back to, also used in the activity log
    private String requireDefaultName(Map<String, ChurchTranslationRequest> texts) {
        String defaultLanguage = displayLanguageResolver.defaultCode();
        ChurchTranslationRequest defaultTexts = texts.get(defaultLanguage);
        if (defaultTexts == null || defaultTexts.name() == null) {
            throw new BusinessValidationException(
                    "The church needs a name in the default language ('" + defaultLanguage + "')",
                    "CHURCH_NAME_REQUIRED");
        }
        return defaultTexts.name();
    }

    private Country findCountry(String code) {
        return countryRepository.findById(code)
                .orElseThrow(() -> new BusinessValidationException(
                        "Unknown country: '" + code + "'", "UNKNOWN_COUNTRY"));
    }

    // ownId is the church being edited, which may keep its slug; null when creating
    private void requireFreeSlug(String slug, UUID ownId) {
        Optional<Church> found = churchRepository.findBySlug(slug);
        if (found.isEmpty()) {
            return;
        }
        Church other = found.get();
        if (other.getId().equals(ownId)) {
            return;
        }
        if (other.isInTrash()) {
            throw new ConflictException("A church in the trash uses this slug: restore it or pick another slug",
                    "CHURCH_SLUG_IN_TRASH");
        }
        throw new ConflictException("Another church already uses this slug", "CHURCH_SLUG_TAKEN");
    }

    private static boolean hasSameFields(Church church, ChurchRequest request) {
        return church.getType() == request.type()
                && church.getSlug().equals(request.slug())
                && church.getCountry().getCode().equals(request.countryCode())
                && church.getCity().equals(request.city())
                && Objects.equals(church.getAddress(), request.address())
                && Numbers.isSame(church.getLatitude(), request.latitude())
                && Numbers.isSame(church.getLongitude(), request.longitude());
    }

    private static boolean hasSameTexts(Church church, Map<String, ChurchTranslationRequest> texts) {
        if (church.getTranslations().size() != texts.size()) {
            return false;
        }
        for (ChurchTranslation stored : church.getTranslations()) {
            ChurchTranslationRequest sent = texts.get(stored.getLanguage().getCode());
            boolean same = sent != null
                    && Objects.equals(stored.getName(), sent.name())
                    && Objects.equals(stored.getCity(), sent.city())
                    && Objects.equals(stored.getDescription(), sent.description());
            if (!same) {
                return false;
            }
        }
        return true;
    }

    // Edits the existing rows instead of replacing them all: Hibernate inserts before it deletes, so a
    // new "en" row would clash with the old one (one row per church and language)
    private static void applyTranslations(Church church, Map<String, ChurchTranslationRequest> texts,
                                          Map<String, Language> languages) {
        church.getTranslations().removeIf(stored -> !texts.containsKey(stored.getLanguage().getCode()));

        for (ChurchTranslationRequest sent : texts.values()) {
            ChurchTranslation stored = findTranslation(church, sent.languageCode());
            if (stored == null) {
                Language language = languages.get(sent.languageCode());
                church.getTranslations().add(
                        new ChurchTranslation(church, language, sent.name(), sent.city(), sent.description()));
            } else {
                stored.setTexts(sent.name(), sent.city(), sent.description());
            }
        }
    }

    private static ChurchTranslation findTranslation(Church church, String languageCode) {
        for (ChurchTranslation translation : church.getTranslations()) {
            if (translation.getLanguage().getCode().equals(languageCode)) {
                return translation;
            }
        }
        return null;
    }

    // Only owners and editors write, so the answers to create and update always show the note
    private DashboardChurchResponse toResponse(Church church, boolean showConsentNote) {
        ChurchImageService.Photos photos = churchImageService.findPhotos(church.getId());
        return new DashboardChurchResponse(
                church.getId(),
                church.getType(),
                church.getSlug(),
                church.getCountry().getCode(),
                church.getCity(),
                church.getAddress(),
                church.getLatitude(),
                church.getLongitude(),
                translations(church),
                churchContactService.toResponse(church, showConsentNote),
                churchMeetingService.toResponse(church),
                photos.cover(),
                photos.gallery(),
                church.getCreatedAt(),
                church.getUpdatedAt(),
                church.getVersion());
    }

    // Only when it adds something: no translation in `language`, or the same as the local name, gives null
    private static String localizedCity(Church church, String language) {
        String translated = Translations.in(church.getTranslations(), language, ChurchTranslation::getCity);
        if (translated == null) {
            return null;
        }
        if (translated.equals(church.getCity())) {
            return null;
        }
        return translated;
    }

    // As stored, no fallback; the default language first, then the others by code, so the form keeps its order
    private List<ChurchTranslationResponse> translations(Church church) {
        String defaultLanguage = displayLanguageResolver.defaultCode();

        List<ChurchTranslationResponse> result = new ArrayList<>();
        for (ChurchTranslation translation : Translations.defaultFirst(church.getTranslations(), defaultLanguage)) {
            result.add(new ChurchTranslationResponse(
                    translation.getLanguage().getCode(),
                    translation.getName(),
                    translation.getCity(),
                    translation.getDescription()));
        }
        return result;
    }
}
