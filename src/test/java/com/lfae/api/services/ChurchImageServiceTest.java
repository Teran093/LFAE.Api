package com.lfae.api.services;

import com.lfae.api.exceptions.AppException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.models.dto.GalleryOrderRequest;
import com.lfae.api.models.dto.ImageFramingDto;
import com.lfae.api.models.dto.ImageTranslationRequest;
import com.lfae.api.models.dto.ImageTranslationResponse;
import com.lfae.api.models.dto.ImageUpdateRequest;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A church's photos: uploading (the checks, where each photo goes), editing their texts, reordering
 * the gallery and deleting, with their activity lines. Files go to an in-memory storage; how they
 * follow the transaction is in ImageFilesTest.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ChurchImageService.class, ImageService.class, DisplayLanguageResolver.class, ImageFiles.class, ImageUrls.class})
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
    private JdbcClient jdbcClient;

    @Autowired
    private Clock clock;

    private User editor;
    private UUID churchId;

    @BeforeEach
    void createChurch() {
        // The storage bean lives as long as the cached context: start each test empty
        storage.keys().clear();
        editor = TestUsers.save(userRepository, clock, Role.EDITOR);
        churchId = church("lisboa", "Church in Lisbon");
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
        // Photos are not in the form: a form opened before is still up to date
        assertThat(church.getVersion()).isEqualTo(1);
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
        assertRefused(gallery(alt("A park")), new byte[ImageService.MAX_BYTES + 1], "IMAGE_TOO_LARGE");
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

    @Test
    void editsTheTextsInPlace() throws IOException {
        UUID id = service.upload(editor.getId(), churchId, gallery(
                new ImageTranslationRequest("en", "Young people reading", "Youth meeting"),
                new ImageTranslationRequest("pt", "Jovens a ler", null)), fixture("lossy-40x30.webp")).id();
        forget();

        DashboardImageResponse response = service.update(editor.getId(), churchId, id, texts(
                new ImageTranslationRequest("es", "Jóvenes leyendo", "Reunión de jóvenes"),
                new ImageTranslationRequest("en", "Young people reading together", null)));
        forget();

        // Portuguese left out, so deleted; Spanish added; English edited
        assertThat(response.translations()).containsExactly(
                new ImageTranslationResponse("en", "Young people reading together", null),
                new ImageTranslationResponse("es", "Jóvenes leyendo", "Reunión de jóvenes"));
        assertThat(imageRepository.findById(id).orElseThrow().getTranslations()).hasSize(2);
        assertThat(activityLogRepository.findAll()).hasSize(2);
    }

    @Test
    void savingTheSameTextsLogsNothing() throws IOException {
        UUID id = service.upload(editor.getId(), churchId, gallery(alt("A park")), fixture("lossy-40x30.webp")).id();
        forget();

        service.update(editor.getId(), churchId, id, texts(alt("A park")));

        assertThat(activityLogRepository.findAll()).hasSize(1);
    }

    @Test
    void editedTextsFollowTheSameRules() throws IOException {
        UUID cover = service.upload(editor.getId(), churchId, cover(alt("The door")), fixture("lossy-40x30.webp")).id();
        forget();

        assertThatThrownBy(() -> service.update(editor.getId(), churchId, cover,
                texts(new ImageTranslationRequest("en", "The door", "Our church"))))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo("COVER_CAPTION_NOT_ALLOWED");
        assertThatThrownBy(() -> service.update(editor.getId(), churchId, cover,
                texts(new ImageTranslationRequest("pt", "A porta", null))))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo("IMAGE_ALT_REQUIRED");
    }

    @Test
    void aCoverIsCentredUnlessTheUploadSaysOtherwise() throws IOException {
        DashboardImageResponse centred = service.upload(editor.getId(), churchId, cover(alt("The door")), fixture("lossy-40x30.webp"));
        forget();
        assertThat(storedFraming(centred.id())).isEqualTo(framing("50.00", "50.00", "1.00"));

        DashboardImageResponse framed = service.upload(editor.getId(), churchId, new ImageUploadRequest(
                ImageKind.COVER, List.of(alt("The door")), framing("30.5", "12.25", "1.4")), fixture("lossy-40x30.webp"));
        forget();
        assertThat(framed.framing()).isEqualTo(framing("30.5", "12.25", "1.4"));
        assertThat(storedFraming(framed.id())).isEqualTo(framing("30.50", "12.25", "1.40"));
    }

    @Test
    void aCoverCanBeFramedAgainWithoutUploadingIt() throws IOException {
        UUID id = service.upload(editor.getId(), churchId, cover(alt("The door")), fixture("lossy-40x30.webp")).id();
        forget();

        service.update(editor.getId(), churchId, id, new ImageUpdateRequest(List.of(alt("The door")), framing("0", "100", "2")));
        forget();

        assertThat(storedFraming(id)).isEqualTo(framing("0.00", "100.00", "2.00"));
        assertThat(storage.keys()).hasSize(1);
        assertThat(activityLogRepository.findAll()).hasSize(2);
    }

    @Test
    void savingTheSameFramingLogsNothing() throws IOException {
        UUID id = service.upload(editor.getId(), churchId, new ImageUploadRequest(
                ImageKind.COVER, List.of(alt("The door")), framing("30", "12.5", "1.5")), fixture("lossy-40x30.webp")).id();
        forget();

        // The same numbers written differently: 30 is 30.0
        service.update(editor.getId(), churchId, id, new ImageUpdateRequest(List.of(alt("The door")), framing("30.0", "12.50", "1.5")));

        assertThat(activityLogRepository.findAll()).hasSize(1);
    }

    @Test
    void editingOnlyTheTextsKeepsTheFraming() throws IOException {
        UUID id = service.upload(editor.getId(), churchId, new ImageUploadRequest(
                ImageKind.COVER, List.of(alt("The door")), framing("30", "12.5", "1.5")), fixture("lossy-40x30.webp")).id();
        forget();

        service.update(editor.getId(), churchId, id, texts(alt("The open door")));
        forget();

        assertThat(storedFraming(id)).isEqualTo(framing("30.00", "12.50", "1.50"));
    }

    @Test
    void aGalleryPhotoHasNoFraming() throws IOException {
        ImageFramingDto framing = framing("30", "30", "1");
        assertThatThrownBy(() -> service.upload(editor.getId(), churchId,
                new ImageUploadRequest(ImageKind.GALLERY, List.of(alt("A park")), framing), fixture("lossy-40x30.webp")))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo("GALLERY_FRAMING_NOT_ALLOWED");
        assertThat(storage.keys()).isEmpty();

        UUID id = service.upload(editor.getId(), churchId, gallery(alt("A park")), fixture("lossy-40x30.webp")).id();
        assertThatThrownBy(() -> service.update(editor.getId(), churchId, id,
                new ImageUpdateRequest(List.of(alt("A park")), framing)))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo("GALLERY_FRAMING_NOT_ALLOWED");
    }

    @Test
    void aPhotoOfAnotherChurchIsNotFound() throws IOException {
        UUID photo = service.upload(editor.getId(), churchId, gallery(alt("A park")), fixture("lossy-40x30.webp")).id();
        UUID porto = church("porto", "Church in Porto");
        forget();

        assertThatThrownBy(() -> service.update(editor.getId(), porto, photo, texts(alt("A park"))))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.delete(editor.getId(), porto, photo))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(imageRepository.findById(photo)).isPresent();
    }

    @Test
    void reordersTheGallery() throws IOException {
        UUID first = uploadGalleryPhoto("A park");
        UUID second = uploadGalleryPhoto("A hall");
        UUID third = uploadGalleryPhoto("A street");
        forget();

        List<DashboardImageResponse> response = service.reorderGallery(editor.getId(), churchId,
                new GalleryOrderRequest(List.of(third, first, second)));
        forget();

        assertThat(response).extracting(DashboardImageResponse::id).containsExactly(third, first, second);
        assertThat(galleryIds()).containsExactly(third, first, second);
        checkPositionsNow();
        assertThat(activityLogRepository.findAll()).hasSize(4);
    }

    @Test
    void theSameOrderLogsNothing() throws IOException {
        UUID first = uploadGalleryPhoto("A park");
        UUID second = uploadGalleryPhoto("A hall");
        forget();

        service.reorderGallery(editor.getId(), churchId, new GalleryOrderRequest(List.of(first, second)));

        assertThat(activityLogRepository.findAll()).hasSize(2);
    }

    @Test
    void anOrderThatIsNotTheGalleryAsksToReload() throws IOException {
        UUID first = uploadGalleryPhoto("A park");
        UUID second = uploadGalleryPhoto("A hall");
        forget();

        List<List<UUID>> wrongOrders = List.of(
                List.of(first),
                List.of(first, first),
                List.of(first, second, UUID.randomUUID()),
                List.of(first, UUID.randomUUID()));
        for (List<UUID> order : wrongOrders) {
            assertThatThrownBy(() -> service.reorderGallery(editor.getId(), churchId, new GalleryOrderRequest(order)))
                    .as(order.toString())
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo("GALLERY_CHANGED");
        }
        assertThat(galleryIds()).containsExactly(first, second);
    }

    @Test
    void deletingAGalleryPhotoClosesTheGap() throws IOException {
        UUID first = uploadGalleryPhoto("A park");
        UUID second = uploadGalleryPhoto("A hall");
        UUID third = uploadGalleryPhoto("A street");
        String secondKey = imageRepository.findById(second).orElseThrow().getStorageKey();
        forget();

        service.delete(editor.getId(), churchId, second);
        forget();

        assertThat(galleryIds()).containsExactly(first, third);
        assertThat(churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(churchId, ImageKind.GALLERY))
                .extracting(ChurchImage::getPosition)
                .containsExactly((short) 0, (short) 1);
        checkPositionsNow();
        assertThat(imageRepository.findById(second)).isEmpty();
        // Its file waits for the commit (ImageFilesTest)
        assertThat(storage.keys()).contains(secondKey);
        assertThat(activityLogRepository.findAll()).hasSize(4);
    }

    @Test
    void deletesTheCover() throws IOException {
        UUID cover = service.upload(editor.getId(), churchId, cover(alt("The door")), fixture("lossy-40x30.webp")).id();
        forget();

        service.delete(editor.getId(), churchId, cover);
        forget();

        assertThat(churchImageRepository.findByChurch_IdAndKind(churchId, ImageKind.COVER)).isEmpty();
        assertThat(imageRepository.findById(cover)).isEmpty();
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

    private UUID uploadGalleryPhoto(String englishAltText) throws IOException {
        return service.upload(editor.getId(), churchId, gallery(alt(englishAltText)), fixture("lossy-40x30.webp")).id();
    }

    private List<UUID> galleryIds() {
        return churchImageRepository.findByChurch_IdAndKindOrderByPositionAsc(churchId, ImageKind.GALLERY)
                .stream().map(ChurchImage::getImageId).toList();
    }

    // Tests never commit, so the deferred position check would never run: force it now
    private ImageFramingDto storedFraming(UUID imageId) {
        return ImageFramingDto.of(imageRepository.findById(imageId).orElseThrow());
    }

    private void checkPositionsNow() {
        jdbcClient.sql("set constraints uq_church_images_position immediate").update();
    }

    private UUID church(String slug, String englishName) {
        Church church = new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, "PT"),
                slug, null, CREATED);
        church.getTranslations().add(new ChurchTranslation(church, entityManager.getReference(Language.class, "en"),
                englishName, null, null));
        return churchRepository.save(church).getId();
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
        return new ImageUploadRequest(ImageKind.GALLERY, List.of(translations), null);
    }

    private static ImageUploadRequest cover(ImageTranslationRequest... translations) {
        return new ImageUploadRequest(ImageKind.COVER, List.of(translations), null);
    }

    private static ImageUpdateRequest texts(ImageTranslationRequest... translations) {
        return new ImageUpdateRequest(List.of(translations), null);
    }

    private static ImageFramingDto framing(String focusX, String focusY, String zoom) {
        return new ImageFramingDto(new BigDecimal(focusX), new BigDecimal(focusY), new BigDecimal(zoom));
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
