package com.lfae.api.config;

import com.lfae.api.exceptions.ServiceUnavailableException;
import com.lfae.api.storage.LocalImageStorage;
import com.lfae.api.storage.UnavailableImageStorage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The storage picked by lfae.images.storage, and what "none" does with files. */
class ImageStorageConfigTest {

    private final ImageStorageConfig config = new ImageStorageConfig();

    @Test
    void localIsAFolderAndNoneRefusesUploads() {
        assertThat(config.imageStorage("local", "target/test-images")).isInstanceOf(LocalImageStorage.class);
        assertThat(config.imageStorage("none", "target/test-images")).isInstanceOf(UnavailableImageStorage.class);
    }

    @Test
    void anUnknownValueStopsTheStart() {
        assertThatThrownBy(() -> config.imageStorage("r2", "target/test-images"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("\"r2\"");
    }

    @Test
    void noneRefusesSavingButLetsDeletingThrough() {
        UnavailableImageStorage storage = new UnavailableImageStorage();

        assertThatThrownBy(() -> storage.save("churches/a.webp", new byte[] {1}, "image/webp"))
                .isInstanceOfSatisfying(ServiceUnavailableException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(e.getErrorCode()).isEqualTo("IMAGE_STORAGE_UNAVAILABLE");
                });
        // A church being deleted for good must not fail because of its photos
        assertThatCode(() -> storage.delete("churches/a.webp")).doesNotThrowAnyException();
    }
}
