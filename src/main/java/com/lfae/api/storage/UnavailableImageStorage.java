package com.lfae.api.storage;

import com.lfae.api.exceptions.ServiceUnavailableException;

/**
 * Production's storage until R2 exists (lfae.images.storage=none): uploads are refused with a 503,
 * because the container's disk is thrown away on every restart and the photo would vanish.
 */
public class UnavailableImageStorage implements ImageStorage {
    public static final String UNAVAILABLE = "IMAGE_STORAGE_UNAVAILABLE";

    // The upload's transaction rolls back, so no row is left without its file
    @Override
    public void save(String key, byte[] content, String contentType) {
        throw new ServiceUnavailableException("Image storage is not set up on this server", UNAVAILABLE);
    }

    // Nothing was ever saved here, so there is nothing to delete: purging a church must still work
    @Override
    public void delete(String key) {
    }
}
