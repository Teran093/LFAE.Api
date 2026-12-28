package com.lfae.api.services;

import com.lfae.api.models.entities.Image;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.support.InMemoryImageStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The weekly sweep: which files it deletes, which it leaves alone, and when it refuses to go on. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ImageSweepServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-27T10:00:00Z");
    private static final Instant LONG_AGO = NOW.minus(Duration.ofDays(30));

    @Autowired
    private ImageRepository imageRepository;

    private final InMemoryImageStorage storage = new InMemoryImageStorage();
    private ImageSweepService service;

    @BeforeEach
    void createService() {
        service = new ImageSweepService(imageRepository, storage, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void deletesFilesWithoutARowOlderThanADay() {
        row("churches/used.webp");
        storage.put("churches/used.webp", LONG_AGO);
        storage.put("churches/orphan.webp", NOW.minus(Duration.ofHours(25)));
        // An upload in progress saves its file before its row
        storage.put("churches/uploading.webp", NOW.minus(Duration.ofHours(23)));

        ImageSweepService.Result result = service.sweep();

        assertThat(result).isEqualTo(new ImageSweepService.Result(1, 0));
        assertThat(storage.keys()).containsExactlyInAnyOrder("churches/used.webp", "churches/uploading.webp");
    }

    @Test
    void countsRowsWithoutTheirFileAndKeepsThem() {
        row("churches/lost.webp");

        assertThat(service.sweep()).isEqualTo(new ImageSweepService.Result(0, 1));
        assertThat(imageRepository.count()).isEqualTo(1);
    }

    @Test
    void refusesToDeleteTooManyFilesAtOnce() {
        for (int i = 0; i <= ImageSweepService.MOST_ORPHANS; i++) {
            storage.put("churches/" + i + ".webp", LONG_AGO);
        }

        assertThatThrownBy(() -> service.sweep())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("51 files");
        assertThat(storage.keys()).hasSize(51);
    }

    private void row(String key) {
        imageRepository.saveAndFlush(new Image(key, Image.WEBP, 40, 30, 640, null, LONG_AGO));
    }
}
