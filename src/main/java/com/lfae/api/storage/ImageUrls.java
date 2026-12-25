package com.lfae.api.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Builds a photo's public address: lfae.images.base-url plus its storage key. */
@Component
public class ImageUrls {
    private final String baseUrl;

    public ImageUrls(@Value("${lfae.images.base-url}") String baseUrl) {
        // A base URL written without its last "/" would glue the key to the host's last word
        if (baseUrl.endsWith("/")) {
            this.baseUrl = baseUrl;
        } else {
            this.baseUrl = baseUrl + "/";
        }
    }

    public String of(String storageKey) {
        return baseUrl + storageKey;
    }
}
