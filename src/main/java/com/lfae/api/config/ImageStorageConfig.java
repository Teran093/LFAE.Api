package com.lfae.api.config;

import com.lfae.api.storage.ImageStorage;
import com.lfae.api.storage.LocalImageStorage;
import com.lfae.api.storage.UnavailableImageStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Picks where image files live from lfae.images.storage: "local" (a folder) or "none" (uploads refused). */
@Configuration
public class ImageStorageConfig {

    // A plain if, not @ConditionalOnProperty: the native image fixes conditions at build time, and
    // the value comes from production's environment when the API starts
    @Bean
    public ImageStorage imageStorage(@Value("${lfae.images.storage}") String storage,
                                     @Value("${lfae.images.local-dir}") String localDir) {
        return switch (storage) {
            case "local" -> new LocalImageStorage(localDir);
            case "none" -> new UnavailableImageStorage();
            default -> throw new IllegalStateException(
                    "lfae.images.storage must be \"local\" or \"none\", not \"" + storage + "\"");
        };
    }
}
