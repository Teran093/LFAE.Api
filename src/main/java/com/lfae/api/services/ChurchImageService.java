package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.ImageTranslationRequest;
import com.lfae.api.models.dto.ImageTranslationResponse;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    /**
     * Adds a photo: a cover replaces the church's cover (its file is deleted after the commit); a
     * gallery photo goes last. A church in the trash is not found.
     *
     * @param file the WebP the dashboard made in the browser
     */
    @Transactional
    public DashboardImageResponse upload(UUID actorId, UUID churchId, ImageUploadRequest request, byte[] file) {
        Church church = churchRepository.findByIdAndDeletedAtIsNull(churchId)
                .orElseThrow(() -> new ResourceNotFoundException("Church", churchId));
        ImageKind kind = request.kind();

        // Every check runs before the first change, so a refused upload leaves nothing behind
        Map<String, ImageTranslationRequest> texts = Translations.sentByLanguage(
                request.translations(), ImageTranslationRequest::languageCode, ImageTranslationRequest::isEmpty);
        requireDefaultAltText(texts);
        if (kind == ImageKind.COVER) {
            refuseCaptions(texts);
        }
        Map<String, Language> languages = Languages.findEach(languageRepository, texts.keySet());
        Webp.Info info = checkFile(file, kind);

        Optional<ChurchImage> oldCover = Optional.empty();
        int position = 0;
        if (kind == ImageKind.COVER) {
            oldCover = churchImageRepository.findByChurch_IdAndKind(churchId, ImageKind.COVER);
        } else {
            position = nextGalleryPosition(churchId);
        }

        Instant now = clock.instant();
        if (oldCover.isPresent()) {
            remove(oldCover.get());
            // Hibernate inserts before it deletes, and the table allows one cover per church: delete it now
            churchImageRepository.flush();
        }

        // The API makes the key: never the uploaded file's name (see docs/images.md)
        String key = "churches/" + UUID.randomUUID() + ".webp";
        imageFiles.saveInTransaction(key, file, Image.WEBP);
        Image image = new Image(key, Image.WEBP, info.width(), info.height(), file.length, actorId, now);
        for (ImageTranslationRequest sent : texts.values()) {
            Language language = languages.get(sent.languageCode());
            image.getTranslations().add(new ImageTranslation(image, language, sent.altText(), sent.caption()));
        }
        imageRepository.save(image);
        if (kind == ImageKind.COVER) {
            churchImageRepository.save(ChurchImage.cover(church, image));
        } else {
            churchImageRepository.save(ChurchImage.galleryPhoto(church, image, position));
        }

        church.setUpdatedBy(actorId);
        church.setUpdatedAt(now);
        String name = church.nameOrCity(displayLanguageResolver.defaultCode());
        activityLogRepository.save(ActivityLog.churchUpdated(actorId, churchId, name, now));
        return toResponse(image);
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

    private DashboardImageResponse toResponse(Image image) {
        String defaultLanguage = displayLanguageResolver.defaultCode();
        List<ImageTranslationResponse> translations = new ArrayList<>();
        for (ImageTranslation translation : Translations.defaultFirst(image.getTranslations(), defaultLanguage)) {
            translations.add(new ImageTranslationResponse(
                    translation.getLanguage().getCode(), translation.getAltText(), translation.getCaption()));
        }
        return new DashboardImageResponse(
                image.getId(), imageUrls.of(image.getStorageKey()), image.getWidth(), image.getHeight(), translations);
    }
}
