package com.lfae.api.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Keeps image files in a local folder (lfae.images.local-dir, ignored by git). Used in
 * development and tests, where LocalImagesConfig serves the folder at /images/. Created by ImageStorageConfig.
 */
public class LocalImageStorage implements ImageStorage {
    private final Path root;

    // The folder is created by the first save, not here: a read-only disk must not stop the API starting
    public LocalImageStorage(String localDir) {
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
    public Optional<byte[]> read(String key) {
        try {
            return Optional.of(Files.readAllBytes(resolve(key)));
        } catch (NoSuchFileException e) {
            return Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read the image " + key, e);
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

    @Override
    public List<StoredFile> list() {
        // The first save creates the folder
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try (Stream<Path> paths = Files.walk(root)) {
            return paths.filter(Files::isRegularFile).map(this::storedFile).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Can't list the images folder", e);
        }
    }

    private StoredFile storedFile(Path file) {
        try {
            // Keys use "/", also on Windows
            String key = root.relativize(file).toString().replace('\\', '/');
            return new StoredFile(key, Files.getLastModifiedTime(file).toInstant());
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read the date of " + file, e);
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
