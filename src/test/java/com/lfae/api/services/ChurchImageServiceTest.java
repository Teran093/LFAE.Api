package com.lfae.api.services;

import com.lfae.api.exceptions.AppException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.ImageTranslationRequest;
import com.lfae.api.models.dto.ImageTranslationResponse;
import com.lfae.api.models.dto.ImageUploadRequest;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchImage;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageKind;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchImageRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.storage.ImageFiles;
import com.lfae.api.storage.ImageUrls;
import com.lfae.api.support.InMemoryImageStorage;
import com.lfae.api.support.TestUsers;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Uploading a church's photos: the checks, where each photo goes, and the activity line. Files go to
 * an in-memory storage; how they follow the transaction is in ImageFilesTest.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ChurchImageService.class, DisplayLanguageResolver.class, ImageFiles.class, ImageUrls.class})
@TestPropertySource(properties = "lfae.images.base-url=https://images.example.org")
class ChurchImageServiceTest {

    private static final Instant CREATED = Instant.parse("2026-11-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-23T10:00:00Z");

    @TestConfiguration
    static class TestBeans {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        InMemoryImageStorage imageStorage() {
            return new InMemoryImageStorage();
        }
    }

    @Autowired
    private ChurchImageService service;

    @Autowired
    private InMemoryImageStorage storage;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private ChurchImageRepository churchImageRepository;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Clock clock;

    private User editor;
    private UUID churchId;

    @BeforeEach
    void createChurch() {
        // The storage bean lives as long as the cached context: start each test empty
        storage.keys().clear();
        editor = TestUsers.save(userRepository, clock, Role.EDITOR);
        Church church = new Church(ChurchType.CHURCH, "lisboa", entityManager.getReference(Country.class, "PT"),
                "Lisboa", null, CREATED);
        church.getTranslations().add(new ChurchTranslation(church, entityManager.getReference(Language.class, "en"),
                "Church in Lisbon", null, null));
        churchId = churchRepository.save(church).getId();
        forget();
    }

    @Test
    void uploadsAGalleryPhotoWithItsTexts() throws IOException {
        byte[] file = fixture("lossy-40x30.webp");

        DashboardImageResponse response = service.upload(editor.getId(), churchId, gallery(
                new ImageTranslationRequest("pt", "Jovens a ler juntos", "Reunião de jovens"),
                new ImageTranslationRequest("en", "Young people reading together", "Youth meeting")), file);
        forget();

        // The file under a key the API made, with exactly the bytes sent
        assertThat(storage.keys()).hasSize(1);
        String key = storage.keys().iterator().next();
        assertThat(key).matches("churches/[0-9a-f-]{36}\\.webp");
        assertThat(storage.get(key)).isEqualTo(file);

        Image image = imageRepository.findById(response.id()).orElseThrow();
        assertThat(image.getStorageKey()).isEqualTo(key);
        assertThat(image.getContentType()).isEqualTo("image/webp");
        assertThat(image.getWidth()).isEqualTo(40);
        assertThat(image.getHeight()).isEqualTo(30);
        assertThat(image.getSizeBytes()).isEqualTo(file.length);
        assertThat(image.getCreatedBy()).isEqualTo(editor.getId());
        assertThat(image.getCreatedAt()).isEqualTo(NOW);

        ChurchImage link = churchImageRepository.findById(response.id()).orElseThrow();
        assertThat(link.getKind()).isEqualTo(ImageKind.GALLERY);
        assertThat(link.getPosition()).isEqualTo((short) 0);

        assertThat(response.url()).isEqualTo("https://images.example.org/" + key);
        assertThat(response.width()).isEqualTo(40);
        // The default language first, then the others
        assertThat(response.translations()).containsExactly(
                new ImageTranslationResponse("en", "Young people reading together", "Youth meeting"),
                new ImageTranslationResponse("pt", "Jovens a ler juntos", "Reunião de jovens"));

        Church church = churchRepository.findById(churchId).orElseThrow();
        assertThat(church.getUpdatedAt()).isEqualTo(NOW);
        assertThat(church.getUpdatedBy()).isEqualTo(editor.getId());
        assertOneUpdateLine();
    }

    @Test
    void galleryPhotosGoLast() throws IOException {
        UUID first = service.upload(editor.getId(), churchId, gallery(alt("A park")), fixture("lossy-40x30.webp")).id();
        UUID second = service.upload(editor.getId(), churchId, gallery(alt("A hall")), fixture("alpha-36x20.webp")).id();
        forget();

        assertThat(churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(churchId, ImageKind.GALLERY))
                .extracting(ChurchImage::getImageId)
                .containsExactly(first, second);
    }

    @Test
    void aNewCoverReplacesTheOldOne() throws IOException {
        UUID old = service.upload(editor.getId(), churchId, cover(alt("The church's door")), fixture("lossy-40x30.webp")).id();
        String oldKey = imageRepository.findById(old).orElseThrow().getStorageKey();
        forget();

        UUID current = service.upload(editor.getId(), churchId, cover(alt("The main hall")), fixture("lossless-24x18.webp")).id();
        forget();

        assertThat(churchImageRepository.findByChurch_IdAndKind(churchId, ImageKind.COVER))
                .hasValueSatisfying(cover -> assertThat(cover.getImageId()).isEqualTo(current));
        // The old row is gone with its texts...
        assertThat(imageRepository.findById(old)).isEmpty();
        // ...but its file waits for the commit, which a test never reaches (ImageFilesTest covers the commit)
        assertThat(storage.keys()).contains(oldKey).hasSize(2);
    }

    @Test
    void aCoverMayBeWiderThanAGalleryPhoto() throws IOException {
        byte[] wide = withWidth(fixture("lossy-40x30.webp"), 1300);

        service.upload(editor.getId(), churchId, cover(alt("The square")), wide);

        assertThatThrownBy(() -> service.upload(editor.getId(), churchId, gallery(alt("The square")), wide))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo("IMAGE_TOO_WIDE");
    }

    @Test
    void theAltTextInTheDefaultLanguageIsRequired() {
        assertRefused(gallery(new ImageTranslationRequest("pt", "Jovens a ler", null),
                new ImageTranslationRequest("en", null, "Youth meeting")), "IMAGE_ALT_REQUIRED");
    }

    @Test
    void aCoverHasNoCaption() {
        assertRefused(cover(new ImageTranslationRequest("en", "The door", "Our church")), "COVER_CAPTION_NOT_ALLOWED");
    }

    @Test
    void refusesFilesThatAreNotStillWebpPhotos() throws IOException {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes(StandardCharsets.UTF_8);
        byte[] animated = fixture("lossy-40x30.webp");
        // VP8X's flags: 0x02 is "animated"
        animated[20] |= 0x02;

        assertRefused(gallery(alt("A park")), svg, "IMAGE_NOT_WEBP");
        assertRefused(gallery(alt("A park")), animated, "IMAGE_ANIMATED");
        assertRefused(gallery(alt("A park")), withExif(fixture("lossy-40x30.webp")), "IMAGE_HAS_METADATA");
        assertRefused(gallery(alt("A park")), new byte[ChurchImageService.MAX_BYTES + 1], "IMAGE_TOO_LARGE");
    }

    @Test
    void aFullGalleryTakesNoMorePhotos() throws IOException {
        Church church = churchRepository.findById(churchId).orElseThrow();
        for (int position = 0; position < ChurchImageService.MAX_GALLERY_PHOTOS; position++) {
            Image image = imageRepository.save(new Image("churches/" + UUID.randomUUID() + ".webp", Image.WEBP,
                    40, 30, 640, editor.getId(), CREATED));
            churchImageRepository.save(ChurchImage.galleryPhoto(church, image, position));
        }
        forget();

        assertRefused(gallery(alt("One too many")), fixture("lossy-40x30.webp"), "GALLERY_FULL");
    }

    @Test
    void aChurchInTheTrashIsNotFound() throws IOException {
        Church church = churchRepository.findById(churchId).orElseThrow();
        church.moveToTrash(editor.getId(), NOW);
        forget();

        assertThatThrownBy(() -> service.upload(editor.getId(), churchId, gallery(alt("A park")), fixture("lossy-40x30.webp")))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(storage.keys()).isEmpty();
    }

    // A refused upload saves no file, no row and no activity line
    private void assertRefused(ImageUploadRequest request, String code) {
        try {
            assertRefused(request, fixture("lossy-40x30.webp"), code);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void assertRefused(ImageUploadRequest request, byte[] file, String code) {
        long imagesBefore = imageRepository.count();

        assertThatThrownBy(() -> service.upload(editor.getId(), churchId, request, file))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(code);
        assertThat(storage.keys()).isEmpty();
        assertThat(imageRepository.count()).isEqualTo(imagesBefore);
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    private void assertOneUpdateLine() {
        List<ActivityLog> lines = activityLogRepository.findAll();
        assertThat(lines).hasSize(1);
        ActivityLog line = lines.getFirst();
        assertThat(line.getAction()).isEqualTo(ActivityAction.UPDATE);
        assertThat(line.getUserId()).isEqualTo(editor.getId());
        assertThat(line.getTargetType()).isEqualTo("church");
        assertThat(line.getTargetId()).isEqualTo(churchId.toString());
        assertThat(line.getTargetName()).isEqualTo("Church in Lisbon");
    }

    private static ImageUploadRequest gallery(ImageTranslationRequest... translations) {
        return new ImageUploadRequest(ImageKind.GALLERY, List.of(translations));
    }

    private static ImageUploadRequest cover(ImageTranslationRequest... translations) {
        return new ImageUploadRequest(ImageKind.COVER, List.of(translations));
    }

    private static ImageTranslationRequest alt(String englishAltText) {
        return new ImageTranslationRequest("en", englishAltText, null);
    }

    private static byte[] fixture(String name) throws IOException {
        try (InputStream in = ChurchImageServiceTest.class.getResourceAsStream("/images/" + name)) {
            assertThat(in).as(name).isNotNull();
            return in.readAllBytes();
        }
    }

    // The same lossy photo, declared `width` pixels wide in both VP8X's canvas and the VP8 frame
    private static byte[] withWidth(byte[] photo, int width) {
        byte[] copy = photo.clone();
        copy[24] = (byte) (width - 1);
        copy[25] = (byte) ((width - 1) >> 8);
        int frame = indexOf(copy, "VP8 ") + 8;
        copy[frame + 6] = (byte) width;
        copy[frame + 7] = (byte) (width >> 8);
        return copy;
    }

    // The photo with an EXIF chunk at the end and its RIFF size fixed
    private static byte[] withExif(byte[] photo) {
        byte[] exif = {'E', 'X', 'I', 'F', 4, 0, 0, 0, 'M', 'M', 0, 42};
        byte[] copy = new byte[photo.length + exif.length];
        System.arraycopy(photo, 0, copy, 0, photo.length);
        System.arraycopy(exif, 0, copy, photo.length, exif.length);
        int riffSize = copy.length - 8;
        copy[4] = (byte) riffSize;
        copy[5] = (byte) (riffSize >> 8);
        copy[6] = (byte) (riffSize >> 16);
        copy[7] = (byte) (riffSize >> 24);
        return copy;
    }

    private static int indexOf(byte[] bytes, String text) {
        byte[] wanted = text.getBytes(StandardCharsets.ISO_8859_1);
        for (int i = 0; i + wanted.length <= bytes.length; i++) {
            boolean found = true;
            for (int j = 0; j < wanted.length; j++) {
                if (bytes[i + j] != wanted[j]) {
                    found = false;
                    break;
                }
            }
            if (found) {
                return i;
            }
        }
        throw new IllegalArgumentException("No " + text + " chunk");
    }

    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
