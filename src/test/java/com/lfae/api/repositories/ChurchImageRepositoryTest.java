package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchImage;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageKind;
import com.lfae.api.models.entities.ImageTranslation;
import com.lfae.api.models.entities.Language;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Images and a church's cover and gallery against the real V4_3 tables. Against lfae_test; each test rolls back. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ChurchImageRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    @Autowired
    private ChurchImageRepository churchImageRepository;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcClient jdbcClient;

    private Church church;

    @BeforeEach
    void createAChurch() {
        Country portugal = entityManager.getReference(Country.class, "PT");
        church = churchRepository.save(new Church(ChurchType.CHURCH, "lisboa", portugal, "Lisboa", null, NOW));
    }

    @Test
    void anImageIsSavedWithItsTexts() {
        Image image = newImage("one");
        image.getTranslations().add(new ImageTranslation(image, language("en"), " People singing in a bright hall ", ""));
        image.getTranslations().add(new ImageTranslation(image, language("es"), null, "Reunión de jóvenes"));
        UUID id = imageRepository.saveAndFlush(image).getId();
        entityManager.clear();

        Image found = imageRepository.findById(id).orElseThrow();

        assertThat(found.getWidth()).isEqualTo(1200);
        assertThat(found.getContentType()).isEqualTo(Image.WEBP);
        assertThat(found.getTranslations())
                .extracting(ImageTranslation::getAltText)
                .containsExactlyInAnyOrder("People singing in a bright hall", null);
    }

    @Test
    void theCoverAndTheGalleryAreKeptApartAndInOrder() {
        Image cover = imageRepository.save(newImage("cover"));
        Image second = imageRepository.save(newImage("second"));
        Image first = imageRepository.save(newImage("first"));
        churchImageRepository.save(ChurchImage.cover(church, cover));
        churchImageRepository.save(ChurchImage.galleryPhoto(church, second, 1));
        churchImageRepository.save(ChurchImage.galleryPhoto(church, first, 0));
        forget();

        ChurchImage foundCover = churchImageRepository.findByChurch_IdAndKind(church.getId(), ImageKind.COVER).orElseThrow();
        List<ChurchImage> gallery = churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(church.getId(), ImageKind.GALLERY);

        assertThat(foundCover.getImageId()).isEqualTo(cover.getId());
        assertThat(foundCover.getPosition()).isNull();
        assertThat(gallery)
                .extracting(ChurchImage::getImageId)
                .containsExactly(first.getId(), second.getId());
        assertThat(churchImageRepository.countByChurch_IdAndKind(church.getId(), ImageKind.GALLERY)).isEqualTo(2);
    }

    @Test
    void twoGalleryPhotosCanSwapPlaces() {
        Image a = imageRepository.save(newImage("a"));
        Image b = imageRepository.save(newImage("b"));
        churchImageRepository.save(ChurchImage.galleryPhoto(church, a, 0));
        churchImageRepository.save(ChurchImage.galleryPhoto(church, b, 1));
        forget();

        List<ChurchImage> gallery = churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(church.getId(), ImageKind.GALLERY);
        gallery.get(0).setPosition(1);
        gallery.get(1).setPosition(0);
        forget();
        // Tests never commit, so run the commit-time check on positions now
        jdbcClient.sql("set constraints uq_church_images_position immediate").update();

        List<ChurchImage> swapped = churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(church.getId(), ImageKind.GALLERY);
        assertThat(swapped)
                .extracting(ChurchImage::getImageId)
                .containsExactly(b.getId(), a.getId());
    }

    @Test
    void twoGalleryPhotosCantEndInTheSamePlace() {
        churchImageRepository.save(ChurchImage.galleryPhoto(church, imageRepository.save(newImage("a")), 0));
        churchImageRepository.save(ChurchImage.galleryPhoto(church, imageRepository.save(newImage("b")), 0));
        forget();

        assertThatThrownBy(() -> jdbcClient.sql("set constraints uq_church_images_position immediate").update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_church_images_position");
    }

    @Test
    void aChurchHasOneCoverAtMost() {
        churchImageRepository.save(ChurchImage.cover(church, imageRepository.save(newImage("cover-1"))));
        churchImageRepository.save(ChurchImage.cover(church, imageRepository.save(newImage("cover-2"))));

        assertThatThrownBy(() -> churchImageRepository.flush())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_church_images_single_cover");
    }

    // Plain SQL, so nothing in Java can hide a missing rule
    @ParameterizedTest
    @CsvSource({
            "focus_x, -0.01, chk_images_focus_x", "focus_x, 100.01, chk_images_focus_x",
            "focus_y, -0.01, chk_images_focus_y", "focus_y, 100.01, chk_images_focus_y",
            "zoom, 0.99, chk_images_zoom", "zoom, 2.01, chk_images_zoom"})
    void theDatabaseRefusesAFramingOutOfRange(String column, String value, String constraint) {
        imageRepository.saveAndFlush(newImage("cover"));

        assertThatThrownBy(() -> jdbcClient.sql("UPDATE images SET " + column + " = " + value).update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    private Image newImage(String name) {
        return new Image("churches/" + name + ".webp", Image.WEBP, 1200, 800, 300_000, null, NOW);
    }

    private Language language(String code) {
        return entityManager.getReference(Language.class, code);
    }

    // Writes to the database and empties Hibernate's cache, so the next read really comes from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
