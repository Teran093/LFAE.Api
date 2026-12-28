package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.GalleryOrderRequest;
import com.lfae.api.models.dto.ImageFramingDto;
import com.lfae.api.models.dto.ImageTranslationRequest;
import com.lfae.api.models.dto.ImageTranslationResponse;
import com.lfae.api.models.dto.ImageUpdateRequest;
import com.lfae.api.models.dto.ImageUploadRequest;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchImage;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageKind;
import com.lfae.api.models.entities.ImageTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchImageRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.storage.ImageFiles;
import com.lfae.api.storage.ImageUrls;
import com.lfae.api.utils.Languages;
import com.lfae.api.utils.Translations;
import com.lfae.api.utils.Webp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A church's cover and gallery as the dashboard manages them. Each change writes one "edited the
 * church" line in the activity log. How files and rows stay together: docs/images.md.
 */
@Service
@Transactional(readOnly = true)
public class ChurchImageService {
    /** A full-width photo, as LFAE.Client's image rules say. */
    public static final int MAX_COVER_WIDTH = 1920;
    /** Gallery photos are never shown full width. */
    public static final int MAX_GALLERY_WIDTH = 1200;
    public static final int MAX_GALLERY_PHOTOS = 20;
    /** As chk_images_size; Spring refuses bigger uploads first, this guards any other caller. */
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    /** A church's photos for the dashboard's form. cover is null when it has none. */
    public record Photos(DashboardImageResponse cover, List<DashboardImageResponse> gallery) {
    }

    private final ChurchRepository churchRepository;
    private final ChurchImageRepository churchImageRepository;
    private final ImageRepository imageRepository;
    private final LanguageRepository languageRepository;
    private final ActivityLogRepository activityLogRepository;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final ImageFiles imageFiles;
    private final ImageUrls imageUrls;
    private final Clock clock;

    public ChurchImageService(ChurchRepository churchRepository,
                              ChurchImageRepository churchImageRepository,
                              ImageRepository imageRepository,
                              LanguageRepository languageRepository,
                              ActivityLogRepository activityLogRepository,
                              DisplayLanguageResolver displayLanguageResolver,
                              ImageFiles imageFiles,
                              ImageUrls imageUrls,
                              Clock clock) {
        this.churchRepository = churchRepository;
        this.churchImageRepository = churchImageRepository;
        this.imageRepository = imageRepository;
        this.languageRepository = languageRepository;
        this.activityLogRepository = activityLogRepository;
        this.displayLanguageResolver = displayLanguageResolver;
        this.imageFiles = imageFiles;
        this.imageUrls = imageUrls;
        this.clock = clock;
    }

    /** The cover and the gallery in its order, every text as stored. */
    public Photos findPhotos(UUID churchId) {
        DashboardImageResponse cover = churchImageRepository.findByChurch_IdAndKind(churchId, ImageKind.COVER)
                .map(link -> toResponse(link.getImage()))
                .orElse(null);
        List<ChurchImage> gallery = churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(churchId, ImageKind.GALLERY);
        return new Photos(cover, toResponses(gallery));
    }

    /**
     * Deletes every photo of a church being deleted for good: the rows now, the files after the
     * commit. Logs nothing: the purge writes its own line.
     */
    @Transactional
    public void deleteAllOf(UUID churchId) {
        for (ChurchImage link : churchImageRepository.findByChurch_Id(churchId)) {
            remove(link);
        }
        // church_images won't let the church go while a row points to it: delete them in the database first
        churchImageRepository.flush();
    }

    /**
     * Adds a photo: a cover replaces the church's cover (its file is deleted after the commit); a
     * gallery photo goes last. A church in the trash is not found.
     *
     * @param file the WebP the dashboard made in the browser
     */
    @Transactional
    public DashboardImageResponse upload(UUID actorId, UUID churchId, ImageUploadRequest request, byte[] file) {
        Church church = findChurch(churchId);
        ImageKind kind = request.kind();

        // Every check runs before the first change, so a refused upload leaves nothing behind
        CheckedTexts texts = checkTexts(request.translations(), kind);
        checkFraming(request.framing(), kind);
        Webp.Info info = checkFile(file, kind);

        Optional<ChurchImage> oldCover = Optional.empty();
        int position = 0;
        if (kind == ImageKind.COVER) {
            oldCover = churchImageRepository.findByChurch_IdAndKind(churchId, ImageKind.COVER);
        } else {
            position = nextGalleryPosition(churchId);
        }

        // The API makes the key: never the uploaded file's name (see docs/images.md). The file goes
        // first: if storage refuses it (503), nothing else has changed yet
        String key = "churches/" + UUID.randomUUID() + ".webp";
        imageFiles.saveInTransaction(key, file, Image.WEBP);

        Instant now = clock.instant();
        if (oldCover.isPresent()) {
            remove(oldCover.get());
            // Hibernate inserts before it deletes, and the table allows one cover per church: delete it now
            churchImageRepository.flush();
        }

        Image image = new Image(key, Image.WEBP, info.width(), info.height(), file.length, actorId, now);
        applyTexts(image, texts);
        applyFraming(image, request.framing());
        imageRepository.save(image);
        if (kind == ImageKind.COVER) {
            churchImageRepository.save(ChurchImage.cover(church, image));
        } else {
            churchImageRepository.save(ChurchImage.galleryPhoto(church, image, position));
        }

        markEdited(actorId, church, now);
        return toResponse(image);
    }

    /**
     * Saves a photo's texts (the whole list, so a language left out is deleted) and, if it comes, a
     * cover's framing. Saving them unchanged logs nothing.
     */
    @Transactional
    public DashboardImageResponse update(UUID actorId, UUID churchId, UUID imageId, ImageUpdateRequest request) {
        Church church = findChurch(churchId);
        ChurchImage link = findLink(church, imageId);
        CheckedTexts texts = checkTexts(request.translations(), link.getKind());
        checkFraming(request.framing(), link.getKind());

        Image image = link.getImage();
        if (hasSameTexts(image, texts.byLanguage()) && hasSameFraming(image, request.framing())) {
            return toResponse(image);
        }
        applyTexts(image, texts);
        applyFraming(image, request.framing());
        markEdited(actorId, church, clock.instant());
        return toResponse(image);
    }

    /**
     * Puts the gallery in the order sent, which must list exactly its photos: if someone added or
     * deleted one meanwhile, a 409 asks to reload. The same order logs nothing.
     */
    @Transactional
    public List<DashboardImageResponse> reorderGallery(UUID actorId, UUID churchId, GalleryOrderRequest request) {
        Church church = findChurch(churchId);
        List<ChurchImage> gallery = churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(churchId, ImageKind.GALLERY);

        Map<UUID, ChurchImage> byId = new HashMap<>();
        for (ChurchImage photo : gallery) {
            byId.put(photo.getImageId(), photo);
        }
        List<UUID> sent = request.imageIds();
        Set<UUID> sentOnce = new HashSet<>(sent);
        boolean sameList = sent.size() == gallery.size() && sentOnce.size() == sent.size() && byId.keySet().equals(sentOnce);
        if (!sameList) {
            throw new ConflictException("The gallery has changed: reload it and try again", "GALLERY_CHANGED");
        }

        List<ChurchImage> reordered = new ArrayList<>();
        for (UUID id : sent) {
            reordered.add(byId.get(id));
        }
        if (reordered.equals(gallery)) {
            return toResponses(gallery);
        }
        // Two photos may hold the same position for a moment: the table checks positions at the commit
        for (int position = 0; position < reordered.size(); position++) {
            reordered.get(position).setPosition(position);
        }
        markEdited(actorId, church, clock.instant());
        return toResponses(reordered);
    }

    /** Deletes a photo; its file goes after the commit. The gallery photos after it move up, leaving no gap. */
    @Transactional
    public void delete(UUID actorId, UUID churchId, UUID imageId) {
        Church church = findChurch(churchId);
        ChurchImage link = findLink(church, imageId);

        if (link.getKind() == ImageKind.GALLERY) {
            int removedPosition = link.getPosition();
            for (ChurchImage photo : churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(churchId, ImageKind.GALLERY)) {
                if (photo.getPosition() > removedPosition) {
                    photo.setPosition(photo.getPosition() - 1);
                }
            }
        }
        remove(link);
        markEdited(actorId, church, clock.instant());
    }

    private Church findChurch(UUID churchId) {
        return churchRepository.findByIdAndDeletedAtIsNull(churchId)
                .orElseThrow(() -> new ResourceNotFoundException("Church", churchId));
    }

    // A photo of another church is "not found" too, so ids from one church never act on another
    private ChurchImage findLink(Church church, UUID imageId) {
        return churchImageRepository.findById(imageId)
                .filter(link -> link.getChurch().getId().equals(church.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Image", imageId));
    }

    // Every photo change is an edit of the church: its date moves and one activity line is written
    private void markEdited(UUID actorId, Church church, Instant now) {
        church.setUpdatedBy(actorId);
        church.setUpdatedAt(now);
        String name = church.nameOrCity(displayLanguageResolver.defaultCode());
        activityLogRepository.save(ActivityLog.churchUpdated(actorId, church.getId(), name, now));
    }

    // The website shows gallery photos centred: a framing on one would be saved and never seen
    private static void checkFraming(ImageFramingDto framing, ImageKind kind) {
        if (framing != null && kind == ImageKind.GALLERY) {
            throw new BusinessValidationException("Only a cover can be framed", "GALLERY_FRAMING_NOT_ALLOWED");
        }
    }

    // compareTo, not equals: for BigDecimal, 30 and 30.00 are not equal
    private static boolean hasSameFraming(Image image, ImageFramingDto framing) {
        return framing == null
                || framing.focusX().compareTo(image.getFocusX()) == 0
                && framing.focusY().compareTo(image.getFocusY()) == 0
                && framing.zoom().compareTo(image.getZoom()) == 0;
    }

    private static void applyFraming(Image image, ImageFramingDto framing) {
        if (framing != null) {
            image.setFraming(framing.focusX(), framing.focusY(), framing.zoom());
        }
    }

    // The form's texts by language, and each language's row, checked before any change
    private record CheckedTexts(Map<String, ImageTranslationRequest> byLanguage, Map<String, Language> languages) {
    }

    private CheckedTexts checkTexts(List<ImageTranslationRequest> translations, ImageKind kind) {
        Map<String, ImageTranslationRequest> texts = Translations.sentByLanguage(
                translations, ImageTranslationRequest::languageCode, ImageTranslationRequest::isEmpty);
        requireDefaultAltText(texts);
        if (kind == ImageKind.COVER) {
            refuseCaptions(texts);
        }
        return new CheckedTexts(texts, Languages.findEach(languageRepository, texts.keySet()));
    }

    // Edits the existing rows instead of replacing them all: Hibernate inserts before it deletes, so a
    // new "en" row would clash with the old one (one row per image and language)
    private static void applyTexts(Image image, CheckedTexts texts) {
        Map<String, ImageTranslationRequest> byLanguage = texts.byLanguage();
        image.getTranslations().removeIf(stored -> !byLanguage.containsKey(stored.getLanguage().getCode()));

        for (ImageTranslationRequest sent : byLanguage.values()) {
            ImageTranslation stored = findTranslation(image, sent.languageCode());
            if (stored == null) {
                Language language = texts.languages().get(sent.languageCode());
                image.getTranslations().add(new ImageTranslation(image, language, sent.altText(), sent.caption()));
            } else {
                stored.setTexts(sent.altText(), sent.caption());
            }
        }
    }

    private static ImageTranslation findTranslation(Image image, String languageCode) {
        for (ImageTranslation translation : image.getTranslations()) {
            if (translation.getLanguage().getCode().equals(languageCode)) {
                return translation;
            }
        }
        return null;
    }

    private static boolean hasSameTexts(Image image, Map<String, ImageTranslationRequest> texts) {
        if (image.getTranslations().size() != texts.size()) {
            return false;
        }
        for (ImageTranslation stored : image.getTranslations()) {
            ImageTranslationRequest sent = texts.get(stored.getLanguage().getCode());
            boolean same = sent != null
                    && Objects.equals(stored.getAltText(), sent.altText())
                    && Objects.equals(stored.getCaption(), sent.caption());
            if (!same) {
                return false;
            }
        }
        return true;
    }

    // The rows go now; the file once the transaction commits, since a rollback brings the rows back
    private void remove(ChurchImage link) {
        Image image = link.getImage();
        churchImageRepository.delete(link);
        imageRepository.delete(image);
        imageFiles.deleteAfterCommit(image.getStorageKey());
    }

    // The alt text every other language falls back to: as the default-name rule in CLAUDE.md
    private void requireDefaultAltText(Map<String, ImageTranslationRequest> texts) {
        String defaultLanguage = displayLanguageResolver.defaultCode();
        ImageTranslationRequest defaultTexts = texts.get(defaultLanguage);
        if (defaultTexts == null || defaultTexts.altText() == null) {
            throw new BusinessValidationException(
                    "The photo needs an alt text in the default language ('" + defaultLanguage + "')",
                    "IMAGE_ALT_REQUIRED");
        }
    }

    // The website never shows a caption on the cover, so storing one would only mislead
    private static void refuseCaptions(Map<String, ImageTranslationRequest> texts) {
        for (ImageTranslationRequest sent : texts.values()) {
            if (sent.caption() != null) {
                throw new BusinessValidationException("A cover has no caption", "COVER_CAPTION_NOT_ALLOWED");
            }
        }
    }

    private static Webp.Info checkFile(byte[] file, ImageKind kind) {
        if (file.length > MAX_BYTES) {
            throw new BusinessValidationException("The photo is larger than 2 MB", "IMAGE_TOO_LARGE");
        }
        Optional<Webp.Info> read = Webp.read(file);
        if (read.isEmpty()) {
            throw new BusinessValidationException("The file is not a WebP image", "IMAGE_NOT_WEBP");
        }
        Webp.Info info = read.get();
        if (info.animated()) {
            throw new BusinessValidationException("Animated images are not accepted", "IMAGE_ANIMATED");
        }
        // EXIF and XMP may hold where the photo was taken; the dashboard's conversion never adds them
        if (info.hasMetadata()) {
            throw new BusinessValidationException(
                    "The photo still has its metadata (EXIF or XMP): convert it in the dashboard", "IMAGE_HAS_METADATA");
        }
        int maxWidth = MAX_GALLERY_WIDTH;
        if (kind == ImageKind.COVER) {
            maxWidth = MAX_COVER_WIDTH;
        }
        if (info.width() > maxWidth) {
            throw new BusinessValidationException(
                    "The photo is " + info.width() + " px wide; at most " + maxWidth + " px", "IMAGE_TOO_WIDE");
        }
        return info;
    }

    // After the last photo. Two uploads at the same moment get the same position: the deferred unique
    // check refuses the second at the commit (a 409)
    private int nextGalleryPosition(UUID churchId) {
        List<ChurchImage> gallery = churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(churchId, ImageKind.GALLERY);
        if (gallery.size() >= MAX_GALLERY_PHOTOS) {
            throw new ConflictException(
                    "The gallery already has " + MAX_GALLERY_PHOTOS + " photos: delete one first", "GALLERY_FULL");
        }
        if (gallery.isEmpty()) {
            return 0;
        }
        return gallery.getLast().getPosition() + 1;
    }

    private List<DashboardImageResponse> toResponses(List<ChurchImage> links) {
        List<DashboardImageResponse> result = new ArrayList<>();
        for (ChurchImage link : links) {
            result.add(toResponse(link.getImage()));
        }
        return result;
    }

    private DashboardImageResponse toResponse(Image image) {
        String defaultLanguage = displayLanguageResolver.defaultCode();
        List<ImageTranslationResponse> translations = new ArrayList<>();
        for (ImageTranslation translation : Translations.defaultFirst(image.getTranslations(), defaultLanguage)) {
            translations.add(new ImageTranslationResponse(
                    translation.getLanguage().getCode(), translation.getAltText(), translation.getCaption()));
        }
        return new DashboardImageResponse(
                image.getId(), imageUrls.of(image.getStorageKey()), image.getWidth(), image.getHeight(),
                ImageFramingDto.of(image), translations);
    }
}
