package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchContactResponse;
import com.lfae.api.models.dto.ChurchDetailResponse;
import com.lfae.api.models.dto.ChurchSummaryResponse;
import com.lfae.api.models.dto.CountryResponse;
import com.lfae.api.models.dto.ImageResponse;
import com.lfae.api.models.dto.MeetingResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchImage;
import com.lfae.api.models.entities.ChurchMeeting;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.CountryTranslation;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageKind;
import com.lfae.api.models.entities.ImageTranslation;
import com.lfae.api.models.entities.MeetingTypeTranslation;
import com.lfae.api.repositories.ChurchImageRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.CountryTranslationRepository;
import com.lfae.api.utils.Translations;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The churches as the website shows them, with every text in the requested language. A missing text
 * falls back on its own: names, descriptions, meeting types and alt texts to the default language
 * (English), the city straight to its local name.
 */
@Service
@Transactional(readOnly = true)
public class PublicChurchService {

    private final ChurchRepository churchRepository;
    private final ChurchImageRepository churchImageRepository;
    private final CountryTranslationRepository countryTranslationRepository;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final String imagesBaseUrl;

    public PublicChurchService(ChurchRepository churchRepository,
                               ChurchImageRepository churchImageRepository,
                               CountryTranslationRepository countryTranslationRepository,
                               DisplayLanguageResolver displayLanguageResolver,
                               @Value("${lfae.images.base-url}") String imagesBaseUrl) {
        this.churchRepository = churchRepository;
        this.churchImageRepository = churchImageRepository;
        this.countryTranslationRepository = countryTranslationRepository;
        this.displayLanguageResolver = displayLanguageResolver;
        this.imagesBaseUrl = withTrailingSlash(imagesBaseUrl);
    }

    /**
     * Every church not in the trash, sorted by country name and then by city as they read in `lang`.
     * An unknown country gives an empty list.
     */
    public List<ChurchSummaryResponse> findAll(String countryCode, String lang) {
        String language = displayLanguageResolver.resolve(lang);
        String fallback = displayLanguageResolver.defaultCode();

        List<Church> churches;
        if (countryCode == null || countryCode.isBlank()) {
            churches = churchRepository.findByDeletedAtIsNull();
        } else {
            churches = churchRepository.findByCountry_CodeAndDeletedAtIsNull(countryCode.trim().toUpperCase(Locale.ROOT));
        }

        // Two queries for the whole list, not two per church
        Map<String, String> countryNames = countryNames(language, fallback);
        Map<UUID, ChurchImage> covers = coversOf(churches);

        List<ChurchSummaryResponse> result = new ArrayList<>();
        for (Church church : churches) {
            ImageResponse cover = null;
            ChurchImage coverImage = covers.get(church.getId());
            if (coverImage != null) {
                cover = toImage(coverImage.getImage(), language, fallback);
            }
            result.add(new ChurchSummaryResponse(
                    church.getSlug(),
                    church.getType(),
                    name(church, language, fallback),
                    city(church, language),
                    country(church, countryNames),
                    church.getAddress(),
                    church.getLatitude(),
                    church.getLongitude(),
                    meetings(church, language, fallback),
                    cover));
        }

        // A Collator sorts like a person of that language would: "Ávila" next to "Avilés", not after "Zaragoza"
        Collator collator = Collator.getInstance(Locale.forLanguageTag(language));
        Comparator<ChurchSummaryResponse> byCountry = Comparator.comparing(c -> c.country().name(), collator);
        Comparator<ChurchSummaryResponse> byCity = Comparator.comparing(ChurchSummaryResponse::city, collator);
        result.sort(byCountry.thenComparing(byCity));
        return result;
    }

    /** One church's page. A church in the trash, or a slug nobody uses, is not found (404). */
    public ChurchDetailResponse findBySlug(String slug, String lang) {
        String language = displayLanguageResolver.resolve(lang);
        String fallback = displayLanguageResolver.defaultCode();

        Church church = churchRepository.findBySlugAndDeletedAtIsNull(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Church", slug));

        ImageResponse cover = null;
        Optional<ChurchImage> coverImage = churchImageRepository.findByChurch_IdAndKind(church.getId(), ImageKind.COVER);
        if (coverImage.isPresent()) {
            cover = toImage(coverImage.get().getImage(), language, fallback);
        }

        List<ImageResponse> gallery = new ArrayList<>();
        List<ChurchImage> galleryImages =
                churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(church.getId(), ImageKind.GALLERY);
        for (ChurchImage galleryImage : galleryImages) {
            gallery.add(toImage(galleryImage.getImage(), language, fallback));
        }

        String description = Translations.pick(church.getTranslations(), language, fallback,
                ChurchTranslation::getDescription);

        return new ChurchDetailResponse(
                church.getSlug(),
                church.getType(),
                name(church, language, fallback),
                city(church, language),
                country(church, countryNames(language, fallback)),
                church.getAddress(),
                church.getLatitude(),
                church.getLongitude(),
                meetings(church, language, fallback),
                cover,
                paragraphs(description),
                contact(church),
                gallery);
    }

    private static String name(Church church, String language, String fallback) {
        return Translations.pick(church.getTranslations(), language, fallback, ChurchTranslation::getName);
    }

    // The city in `language` only where one was written ("Lisbon"); otherwise the local name ("Lisboa"),
    // never the English one: a Spanish visitor reads "Lisboa", not "Lisbon"
    private static String city(Church church, String language) {
        String translated = Translations.in(church.getTranslations(), language, ChurchTranslation::getCity);
        if (translated != null) {
            return translated;
        }
        return church.getCity();
    }

    private static CountryResponse country(Church church, Map<String, String> countryNames) {
        String code = church.getCountry().getCode();
        String name = countryNames.get(code);
        if (name == null) {
            name = code;
        }
        return new CountryResponse(code, name);
    }

    /** The meetings by weekday (Monday first, as in ISO) and then by time. */
    private static List<MeetingResponse> meetings(Church church, String language, String fallback) {
        List<ChurchMeeting> sorted = new ArrayList<>(church.getMeetings());
        sorted.sort(Comparator.comparing(ChurchMeeting::getWeekday).thenComparing(ChurchMeeting::getStartTime));

        List<MeetingResponse> result = new ArrayList<>();
        for (ChurchMeeting meeting : sorted) {
            String type = Translations.pick(meeting.getMeetingType().getTranslations(), language, fallback,
                    MeetingTypeTranslation::getName);
            String weekday = meeting.getWeekday().name().toLowerCase(Locale.ROOT);
            result.add(new MeetingResponse(type, weekday, meeting.getStartTime()));
        }
        return result;
    }

    // null when the church has no contact of its own: the website then shows the ministry's
    private static ChurchContactResponse contact(Church church) {
        boolean hasContact = church.getContactName() != null
                || church.getContactEmail() != null
                || church.getContactPhone() != null;
        if (!hasContact) {
            return null;
        }
        return new ChurchContactResponse(church.getContactName(), church.getContactEmail(), church.getContactPhone());
    }

    private ImageResponse toImage(Image image, String language, String fallback) {
        String alt = Translations.pick(image.getTranslations(), language, fallback, ImageTranslation::getAltText);
        String caption = Translations.pick(image.getTranslations(), language, fallback, ImageTranslation::getCaption);
        String url = imagesBaseUrl + image.getStorageKey();
        return new ImageResponse(url, image.getWidth(), image.getHeight(), alt, caption);
    }

    // Country code -> name in `language`, or in `fallback` where it has none
    private Map<String, String> countryNames(String language, String fallback) {
        List<CountryTranslation> translations = countryTranslationRepository.findByLanguage_CodeIn(List.of(language, fallback));

        Map<String, String> names = new HashMap<>();
        for (CountryTranslation translation : translations) {
            String code = translation.getCountry().getCode();
            boolean inWantedLanguage = translation.getLanguage().getCode().equals(language);
            // The wanted language always wins; the fallback only fills a gap
            if (inWantedLanguage || !names.containsKey(code)) {
                names.put(code, translation.getName());
            }
        }
        return names;
    }

    private Map<UUID, ChurchImage> coversOf(List<Church> churches) {
        List<UUID> ids = new ArrayList<>();
        for (Church church : churches) {
            ids.add(church.getId());
        }

        Map<UUID, ChurchImage> covers = new HashMap<>();
        for (ChurchImage cover : churchImageRepository.findByChurch_IdInAndKind(ids, ImageKind.COVER)) {
            covers.put(cover.getChurch().getId(), cover);
        }
        return covers;
    }

    // The description's paragraphs: split at blank lines, never an empty paragraph
    private static List<String> paragraphs(String description) {
        List<String> result = new ArrayList<>();
        if (description == null) {
            return result;
        }
        // \R is any line break (\n or \r\n); a "blank line" may hold spaces
        for (String paragraph : description.split("\\R\\s*\\R")) {
            String trimmed = paragraph.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

    private static String withTrailingSlash(String url) {
        if (url.endsWith("/")) {
            return url;
        }
        return url + "/";
    }
}
