package com.lfae.api.config;

import com.lfae.api.storage.ImageStorage;
import com.lfae.api.storage.LocalImageStorage;
import com.lfae.api.storage.R2ImageStorage;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The storage picked by lfae.images.storage. */
class ImageStorageConfigTest {
    private static final String ENDPOINT = "https://account.eu.r2.cloudflarestorage.com";

    @Test
    void localIsAFolderAndR2IsTheBucket() {
        assertThat(storage("local", "", "")).isInstanceOf(LocalImageStorage.class);
        assertThat(storage("r2", ENDPOINT, "secret")).isInstanceOf(R2ImageStorage.class);
    }

    @Test
    void anUnknownValueStopsTheStart() {
        assertThatThrownBy(() -> storage("s3", "", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("\"s3\"");
    }

    // Better than a dashboard where every upload fails
    @Test
    void r2WithoutAValueStopsTheStart() {
        assertThatThrownBy(() -> storage("r2", "", "secret")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> storage("r2", ENDPOINT, " ")).isInstanceOf(IllegalStateException.class);
    }

    private static ImageStorage storage(String storage, String endpoint, String secret) {
        return new ImageStorageConfig().imageStorage(storage, "target/test-images", endpoint, "photos", "key", secret);
    }
}
