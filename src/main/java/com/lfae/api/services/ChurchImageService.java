package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.GalleryOrderRequest;
import com.lfae.api.models.dto.ImageFramingDto;
import com.lfae.api.models.dto.ImageUpdateRequest;
import com.lfae.api.models.dto.ImageUploadRequest;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchImage;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageKind;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchImageRepository;
import com.lfae.api.repositories.ChurchRepository;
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
    public static final int MAX_GALLERY_PHOTOS = 20;

    /** A church's photos for the dashboard's form. cover is null when it has none. */
    public record Photos(DashboardImageResponse cover, List<DashboardImageResponse> gallery) {
    }

    private final ChurchRepository churchRepository;
    private final ChurchImageRepository churchImageRepository;
    private final ActivityLogRepository activityLogRepository;
    private final DisplayLanguageResolver displayLanguageResolver;
    private final ImageService imageService;
    private final Clock clock;

    public ChurchImageService(ChurchRepository churchRepository,
                              ChurchImageRepository churchImageRepository,
                              ActivityLogRepository activityLogRepository,
                              DisplayLanguageResolver displayLanguageResolver,
                              ImageService imageService,
                              Clock clock) {
        this.churchRepository = churchRepository;
        this.churchImageRepository = churchImageRepository;
        this.activityLogRepository = activityLogRepository;
        this.displayLanguageResolver = displayLanguageResolver;
        this.imageService = imageService;
        this.clock = clock;
    }

    /** The cover and the gallery in its order, every text as stored. */
    public Photos findPhotos(UUID churchId) {
        DashboardImageResponse cover = churchImageRepository.findByChurch_IdAndKind(churchId, ImageKind.COVER)
                .map(link -> imageService.toResponse(link.getImage()))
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
        ImageService.CheckedTexts texts = imageService.checkTexts(request.translations(), kind);
        checkFraming(request.framing(), kind);
        Webp.Info info = ImageService.checkFile(file, kind);

        Optional<ChurchImage> oldCover = Optional.empty();
        int position = 0;
        if (kind == ImageKind.COVER) {
            oldCover = churchImageRepository.findByChurch_IdAndKind(churchId, ImageKind.COVER);
        } else {
            position = nextGalleryPosition(churchId);
        }

        // The file goes first: if storage refuses it (503), nothing else has changed yet
        Instant now = clock.instant();
        Image image = imageService.save("churches", file, info, texts, request.framing(), actorId, now);
        if (oldCover.isPresent()) {
            remove(oldCover.get());
            // Hibernate inserts before it deletes, and the table allows one cover per church: delete it now
            churchImageRepository.flush();
        }

        if (kind == ImageKind.COVER) {
            churchImageRepository.save(ChurchImage.cover(church, image));
        } else {
            churchImageRepository.save(ChurchImage.galleryPhoto(church, image, position));
        }

        markEdited(actorId, church, now);
        return imageService.toResponse(image);
    }

    /**
     * Saves a photo's texts (the whole list, so a language left out is deleted) and, if it comes, a
     * cover's framing. Saving them unchanged logs nothing.
     */
    @Transactional
    public DashboardImageResponse update(UUID actorId, UUID churchId, UUID imageId, ImageUpdateRequest request) {
        Church church = findChurch(churchId);
        ChurchImage link = findLink(church, imageId);
        ImageService.CheckedTexts texts = imageService.checkTexts(request.translations(), link.getKind());
        checkFraming(request.framing(), link.getKind());

        Image image = link.getImage();
        if (imageService.update(image, texts, request.framing())) {
            markEdited(actorId, church, clock.instant());
        }
        return imageService.toResponse(image);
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

    private void remove(ChurchImage link) {
        churchImageRepository.delete(link);
        imageService.delete(link.getImage());
    }

    private List<DashboardImageResponse> toResponses(List<ChurchImage> links) {
        List<DashboardImageResponse> result = new ArrayList<>();
        for (ChurchImage link : links) {
            result.add(imageService.toResponse(link.getImage()));
        }
        return result;
    }
}
