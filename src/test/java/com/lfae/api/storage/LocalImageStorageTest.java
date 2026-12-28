package com.lfae.api.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** The local folder that stands in for R2: save, refuse a used key, delete, stay inside the folder. */
class LocalImageStorageTest {
    private static final byte[] CONTENT = {1, 2, 3};

    @TempDir
    private Path folder;

    private Path root;
    private LocalImageStorage storage;

    @BeforeEach
    void createStorage() {
        // A folder that doesn't exist yet: the first save creates it
        root = folder.resolve("images");
        storage = new LocalImageStorage(root.toString());
    }

    @Test
    void savesTheFileUnderItsKey() throws Exception {
        storage.save("churches/a.webp", CONTENT, "image/webp");

        assertThat(Files.readAllBytes(root.resolve("churches/a.webp"))).isEqualTo(CONTENT);
        // No temporary file left behind
        try (var files = Files.list(root.resolve("churches"))) {
            assertThat(files).hasSize(1);
        }
    }

    @Test
    void refusesAKeyAlreadyInUse() throws Exception {
        storage.save("churches/a.webp", CONTENT, "image/webp");

        assertThatThrownBy(() -> storage.save("churches/a.webp", new byte[]{9}, "image/webp"))
                .isInstanceOf(UncheckedIOException.class);
        assertThat(Files.readAllBytes(root.resolve("churches/a.webp"))).isEqualTo(CONTENT);
    }

    @Test
    void readsTheFileAndAnswersEmptyWhenItIsMissing() {
        storage.save("churches/a.webp", CONTENT, "image/webp");

        assertThat(storage.read("churches/a.webp")).hasValueSatisfying(file -> assertThat(file).isEqualTo(CONTENT));
        assertThat(storage.read("churches/b.webp")).isEmpty();
    }

    @Test
    void deletesTheFileAndIgnoresAMissingOne() {
        storage.save("churches/a.webp", CONTENT, "image/webp");

        storage.delete("churches/a.webp");
        storage.delete("churches/a.webp");

        assertThat(root.resolve("churches/a.webp")).doesNotExist();
    }

    @Test
    void listsTheFilesByKey() {
        assertThat(storage.list()).isEmpty();

        storage.save("churches/a.webp", CONTENT, "image/webp");
        storage.save("churches/b.webp", CONTENT, "image/webp");

        assertThat(storage.list()).extracting(StoredFile::key)
                .containsExactlyInAnyOrder("churches/a.webp", "churches/b.webp");
        assertThat(storage.list()).extracting(StoredFile::savedAt)
                .allSatisfy(savedAt -> assertThat(savedAt).isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES)));
    }

    @Test
    void neverLeavesTheFolder() {
        assertThatThrownBy(() -> storage.save("../outside.webp", CONTENT, "image/webp"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.delete("churches/../../outside.webp"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.read("../outside.webp"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(folder.resolve("outside.webp")).doesNotExist();
    }

    @Test
    void givesTheFolderAsALocationEndingInASlash() {
        assertThat(storage.rootLocation()).startsWith("file:").endsWith("/");
    }
}
