package com.lfae.api.services;

import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.storage.ImageStorage;
import com.lfae.api.storage.StoredFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Compares the image files with their rows, as part of the weekly housekeeping. A file without a row
 * is left when deleting it failed after the commit (ImageFiles); nobody can see it, so it is deleted.
 */
@Service
public class ImageSweepService {
    /**
     * More orphans than this means something else is wrong (an empty or older database), so nothing
     * is deleted: photos have no backup.
     */
    static final int MOST_ORPHANS = 50;

    // An upload saves its file a moment before its row: a new file isn't an orphan yet
    private static final Duration MIN_AGE = Duration.ofDays(1);

    private static final Logger log = LoggerFactory.getLogger(ImageSweepService.class);

    private final ImageRepository imageRepository;
    private final ImageStorage storage;
    private final Clock clock;

    public ImageSweepService(ImageRepository imageRepository, ImageStorage storage, Clock clock) {
        this.imageRepository = imageRepository;
        this.storage = storage;
        this.clock = clock;
    }

    /** What a sweep found: files deleted, and rows whose file is missing. */
    public record Result(int orphansDeleted, int rowsWithoutFile) {
    }

    /** Deletes the files with no row. A row with no file is only counted: an editor has to upload the photo again. */
    public Result sweep() {
        Set<String> rowKeys = new HashSet<>(imageRepository.findAllStorageKeys());
        List<StoredFile> files = storage.list();

        Instant cutoff = clock.instant().minus(MIN_AGE);
        List<String> orphans = files.stream()
                .filter(file -> !rowKeys.contains(file.key()) && file.savedAt().isBefore(cutoff))
                .map(StoredFile::key)
                .toList();
        if (orphans.size() > MOST_ORPHANS) {
            throw new IllegalStateException("The sweep found " + orphans.size()
                    + " files without a row and deleted none: check that this is the right database");
        }
        orphans.forEach(storage::delete);

        Set<String> missing = new HashSet<>(rowKeys);
        files.forEach(file -> missing.remove(file.key()));
        if (!missing.isEmpty()) {
            log.warn("Photos whose file is missing, to upload again: {}", missing);
        }
        return new Result(orphans.size(), missing.size());
    }
}
