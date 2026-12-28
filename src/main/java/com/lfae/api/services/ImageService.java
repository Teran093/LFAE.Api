package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.ImageFramingDto;
import com.lfae.api.models.dto.ImageTranslationRequest;
import com.lfae.api.models.dto.ImageTranslationResponse;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageKind;
import com.lfae.api.models.entities.ImageTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.LanguageRepository;
import com.lfae.api.storage.ImageFiles;
import com.lfae.api.storage.ImageUrls;
import com.lfae.api.utils.Languages;
import com.lfae.api.utils.Translations;
import com.lfae.api.utils.Webp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * What every photo has in common, whoever it belongs to: the checks, its file and rows, its texts and
 * its framing. ChurchImageService and EventImageService link it to its owner. See docs/images.md.
 */
@Service
// Always part of the owner's change, never a change of its own
@Transactional(propagation = Propagation.MANDATORY)
public class ImageService {
    /** A full-width photo, as LFAE.Client's image rules say. */
    public static final int MAX_COVER_WIDTH = 1920;
    /** Gallery photos are never shown full width. */
    public static final int MAX_GALLERY_WIDTH = 1200;
    /** As chk_images_size; Spring refuses bigger uploads first, this guards any other caller. */
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    /** The form's texts by language, and each language's row: what checkTexts accepted. */
    public record CheckedTexts(Map<String, ImageTranslationRequest> byLanguage, Map<String, Language> languages) {
    }

    private final ImageRepository imageRepository;
    private final LanguageRepository languageRepository;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final ImageFiles imageFiles;
    private final ImageUrls imageUrls;

    public ImageService(ImageRepository imageRepository,
                        LanguageRepository languageRepository,
                        DisplayLanguageResolver displayLanguageResolver,
                        ImageFiles imageFiles,
                        ImageUrls imageUrls) {
        this.imageRepository = imageRepository;
        this.languageRepository = languageRepository;
        this.displayLanguageResolver = displayLanguageResolver;
        this.imageFiles = imageFiles;
        this.imageUrls = imageUrls;
    }

    /** An alt text in the default language, no caption on a cover, and only known languages. */
    public CheckedTexts checkTexts(List<ImageTranslationRequest> translations, ImageKind kind) {
        Map<String, ImageTranslationRequest> texts = Translations.sentByLanguage(
                translations, ImageTranslationRequest::languageCode, ImageTranslationRequest::isEmpty);
        requireDefaultAltText(texts);
        if (kind == ImageKind.COVER) {
            refuseCaptions(texts);
        }
        return new CheckedTexts(texts, Languages.findEach(languageRepository, texts.keySet()));
    }

    /** A still WebP with no metadata, within the size limits of its kind. */
    public static Webp.Info checkFile(byte[] file, ImageKind kind) {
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

    /**
     * Saves a new photo: its file at once, then its rows. Call it after every check and before any other
     * change, so a storage that refuses the file (503) leaves everything as it was.
     *
     * @param folder  where the file goes: "churches" or "events"
     * @param framing null for the middle
     */
    public Image save(String folder, byte[] file, Webp.Info info, CheckedTexts texts, ImageFramingDto framing,
                      UUID actorId, Instant now) {
        String key = newKey(folder);
        imageFiles.saveInTransaction(key, file, Image.WEBP);

        Image image = new Image(key, Image.WEBP, info.width(), info.height(), file.length, actorId, now);
        applyTexts(image, texts);
        applyFraming(image, framing);
        return imageRepository.save(image);
    }

    /**
     * A new photo with the same picture, texts and framing: a photo belongs to one owner only. Empty when
     * the original's file is missing, since there is nothing to show.
     */
    public Optional<Image> copy(String folder, Image original, UUID actorId, Instant now) {
        String key = newKey(folder);
        if (!imageFiles.copyInTransaction(original.getStorageKey(), key, original.getContentType())) {
            return Optional.empty();
        }

        Image copy = new Image(key, original.getContentType(), original.getWidth(), original.getHeight(),
                original.getSizeBytes(), actorId, now);
        copy.setFraming(original.getFocusX(), original.getFocusY(), original.getZoom());
        for (ImageTranslation texts : original.getTranslations()) {
            copy.getTranslations().add(new ImageTranslation(copy, texts.getLanguage(), texts.getAltText(), texts.getCaption()));
        }
        return Optional.of(imageRepository.save(copy));
    }

    /** Saves the texts and, if it comes, the framing. False when nothing was different. */
    public boolean update(Image image, CheckedTexts texts, ImageFramingDto framing) {
        if (hasSameTexts(image, texts.byLanguage()) && hasSameFraming(image, framing)) {
            return false;
        }
        applyTexts(image, texts);
        applyFraming(image, framing);
        return true;
    }

    /** The rows go now; the file once the transaction commits, since a rollback brings the rows back. */
    public void delete(Image image) {
        imageRepository.delete(image);
        imageFiles.deleteAfterCommit(image.getStorageKey());
    }

    /** The photo for the dashboard, every text as stored. */
    public DashboardImageResponse toResponse(Image image) {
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

    // The API makes the key: never the uploaded file's name (see docs/images.md)
    private static String newKey(String folder) {
        return folder + "/" + UUID.randomUUID() + ".webp";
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
}
