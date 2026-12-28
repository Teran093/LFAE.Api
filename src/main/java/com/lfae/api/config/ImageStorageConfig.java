package com.lfae.api.config;

import com.lfae.api.storage.ImageStorage;
import com.lfae.api.storage.LocalImageStorage;
import com.lfae.api.storage.R2ImageStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Picks where image files live from lfae.images.storage: "local" (a folder) or "r2" (Cloudflare). */
@Configuration
public class ImageStorageConfig {

    // A plain switch, not @ConditionalOnProperty: the native image fixes conditions at build time, and
    // the value may come from the environment when the API starts
    @Bean
    public ImageStorage imageStorage(@Value("${lfae.images.storage}") String storage,
                                     @Value("${lfae.images.local-dir}") String localDir,
                                     @Value("${lfae.images.r2.endpoint}") String endpoint,
                                     @Value("${lfae.images.r2.bucket}") String bucket,
                                     @Value("${lfae.images.r2.access-key-id}") String accessKeyId,
                                     @Value("${lfae.images.r2.secret-access-key}") String secretAccessKey) {
        return switch (storage) {
            case "local" -> new LocalImageStorage(localDir);
            case "r2" -> R2ImageStorage.connect(required("endpoint", endpoint), required("bucket", bucket),
                    required("access-key-id", accessKeyId), required("secret-access-key", secretAccessKey));
            default -> throw new IllegalStateException(
                    "lfae.images.storage must be \"local\" or \"r2\", not \"" + storage + "\"");
        };
    }

    // Fail at startup rather than run with every upload failing
    private static String required(String name, String value) {
        if (value.isBlank()) {
            throw new IllegalStateException("lfae.images.storage=r2 needs lfae.images.r2." + name);
        }
        // A line break pasted with a secret would break every request's signature
        return value.strip();
    }
}
