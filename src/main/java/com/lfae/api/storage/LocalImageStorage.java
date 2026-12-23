package com.lfae.api.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Keeps image files in a local folder (lfae.images.local-dir, ignored by git). Used until R2 exists;
 * LocalImagesConfig serves the folder at /images/ outside production.
 */
@Component
public class LocalImageStorage implements ImageStorage {
    private final Path root;

    // The folder is created by the first save, not here: a read-only disk must not stop the API starting
    public LocalImageStorage(@Value("${lfae.images.local-dir}") String localDir) {
        this.root = Path.of(localDir).toAbsolutePath().normalize();
    }

    /** The folder as a "file:" location ending in "/", which Spring needs to serve what is inside. */
    public String rootLocation() {
        String location = root.toUri().toString();
        if (location.endsWith("/")) {
            return location;
        }
        return location + "/";
    }

    // The content type isn't stored: the folder is served by file extension
    @Override
    public void save(String key, byte[] content, String contentType) {
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            // Written to a temporary file first, so a half-written photo is never served. The move
            // fails if the key is in use (no REPLACE_EXISTING)
            Path temporary = Files.createTempFile(target.getParent(), "upload-", ".tmp");
            try {
                Files.write(temporary, content);
                Files.move(temporary, target);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Can't save the image " + key, e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException("Can't delete the image " + key, e);
        }
    }

    // Keys come from the API, but a key like "../x" must still never leave the folder
    private Path resolve(String key) {
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root) || target.equals(root)) {
            throw new IllegalArgumentException("Image key outside the images folder: " + key);
        }
        return target;
    }
}
