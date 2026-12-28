package com.lfae.api.storage;

import java.util.List;
import java.util.Optional;

/**
 * Where image files live: a local folder in development and tests, R2 in production.
 * Keys are made by the API ("churches/<uuid>.webp"), never taken from what a user sends.
 */
public interface ImageStorage {
    /** Saves a new file. A key already in use is refused: images never change, a new photo gets a new key. */
    void save(String key, byte[] content, String contentType);

    /** The file's bytes, or empty when there is no such file. */
    Optional<byte[]> read(String key);

    /** Deletes the file. A missing one is not an error, so deleting twice is harmless. */
    void delete(String key);

    /** Every file there is, for the weekly sweep. */
    List<StoredFile> list();
}
