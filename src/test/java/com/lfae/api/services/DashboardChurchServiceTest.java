package com.lfae.api.services;

import com.lfae.api.config.ClockConfig;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchTranslationResponse;
import com.lfae.api.models.dto.DashboardChurchResponse;
import com.lfae.api.models.dto.DashboardChurchSummaryResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.models.dto.DashboardImageResponse;
import com.lfae.api.repositories.ChurchImageRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.ImageTestBeans;
import com.lfae.api.support.TestImages;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the dashboard reads: the list in English, and one church exactly as stored for the form. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DashboardChurchService.class, EventDays.class, ChurchContactService.class, ChurchMeetingService.class, CountryNameService.class, DisplayLanguageResolver.class, ClockConfig.class, ImageTestBeans.class})
class DashboardChurchServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    @Autowired
    private DashboardChurchService service;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private ChurchImageRepository churchImageRepository;

    @Autowired
    private EntityManager entityManager;

    private Church lisboa;

    @BeforeEach
    void createLisbon() {
        lisboa = new Church(ChurchType.CHURCH, "lisboa", entityManager.getReference(Country.class, "PT"), "Lisboa", null, NOW);
        lisboa.setAddress("Rua Example 1");
        lisboa.setPosition(new BigDecimal("38.722252"), new BigDecimal("-9.139337"));
        // Saved in this order on purpose: the form must get English first, then the rest by code.
        // Spanish writes the city as the local name; Portuguese only has a description
        lisboa.getTranslations().add(new ChurchTranslation(lisboa, language("pt"), null, null, "Um parágrafo."));
        lisboa.getTranslations().add(new ChurchTranslation(lisboa, language("es"), "Iglesia en Lisboa", "Lisboa", null));
        lisboa.getTranslations().add(new ChurchTranslation(lisboa, language("en"), "Church in Lisbon", "Lisbon",
                "First paragraph.\n\nSecond paragraph."));
        churchRepository.save(lisboa);
    }

    @Test
    void theListLeavesOutTheTrashAndIsSortedByCountryThenCity() {
        churchRepository.save(newChurch("sevilla", "ES", "Sevilla"));
        churchRepository.save(newChurch("avila", "ES", "Ávila"));
        Church trashed = newChurch("porto", "PT", "Porto");
        trashed.moveToTrash(editor().getId(), NOW);
        churchRepository.save(trashed);
        forget();

        List<DashboardChurchSummaryResponse> all = service.findAll("en");

        // Portugal before Spain (English names), Ávila before Sevilla; Porto is in the trash
        assertThat(all)
                .extracting(DashboardChurchSummaryResponse::slug)
                .containsExactly("lisboa", "avila", "sevilla");
        DashboardChurchSummaryResponse inList = all.get(0);
        assertThat(inList.id()).isEqualTo(lisboa.getId());
        assertThat(inList.name()).isEqualTo("Church in Lisbon");
        // The local name, as stored and edited, and the English one next to it
        assertThat(inList.city()).isEqualTo("Lisboa");
        assertThat(inList.localizedCity()).isEqualTo("Lisbon");
        assertThat(inList.country().name()).isEqualTo("Portugal");
        assertThat(inList.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void theListComesInAnyExistingLanguageEvenAnInactiveOne() {
        churchRepository.save(newChurch("sevilla", "ES", "Sevilla"));
        forget();

        // Spanish is inactive in the seed: the website would answer in English, the dashboard doesn't
        List<DashboardChurchSummaryResponse> spanish = service.findAll("es");

        // España before Portugal, now in Spanish
        assertThat(spanish)
                .extracting(DashboardChurchSummaryResponse::slug)
                .containsExactly("sevilla", "lisboa");
        assertThat(spanish.get(0).country().name()).isEqualTo("España");
        // No Spanish name for Sevilla: English
        assertThat(spanish.get(0).name()).isEqualTo("Church in Sevilla");
        assertThat(spanish.get(1).name()).isEqualTo("Iglesia en Lisboa");
        // Spanish writes "Lisboa", the same as the local name: nothing to add
        assertThat(spanish.get(1).localizedCity()).isNull();
        // Sevilla has no Spanish city at all
        assertThat(spanish.get(0).localizedCity()).isNull();
    }

    @Test
    void anUnknownLanguageGetsTheDefaultOne() {
        forget();

        assertThat(service.findAll("xx").getFirst().name()).isEqualTo("Church in Lisbon");
        assertThat(service.findAll(null).getFirst().name()).isEqualTo("Church in Lisbon");
        // German exists but this church has no German texts: its name falls back to English
        DashboardChurchSummaryResponse german = service.findAll("de").getFirst();
        assertThat(german.name()).isEqualTo("Church in Lisbon");
        assertThat(german.localizedCity()).isNull();
    }

    @Test
    void oneChurchComesWithEveryTranslationAsStored() {
        forget();

        DashboardChurchResponse church = service.findById(lisboa.getId(), Role.EDITOR);

        assertThat(church.slug()).isEqualTo("lisboa");
        assertThat(church.countryCode()).isEqualTo("PT");
        assertThat(church.city()).isEqualTo("Lisboa");
        assertThat(church.address()).isEqualTo("Rua Example 1");
        assertThat(church.latitude()).isEqualByComparingTo("38.722252");
        assertThat(church.createdAt()).isEqualTo(NOW);
        assertThat(church.translations())
                .extracting(ChurchTranslationResponse::languageCode)
                .containsExactly("en", "es", "pt");
        // The description whole, for the textarea
        assertThat(church.translations().get(0).description()).isEqualTo("First paragraph.\n\nSecond paragraph.");
        // No fallback: Portuguese has no name and Spanish no description, so the form shows them empty
        assertThat(church.translations().get(2).name()).isNull();
        assertThat(church.translations().get(1).description()).isNull();
    }

    @Test
    void oneChurchComesWithItsCoverAndGalleryInOrder() {
        TestImages.cover(imageRepository, churchImageRepository, lisboa, language("en"), "The door", NOW);
        // Saved out of order on purpose: the answer follows the positions
        TestImages.galleryPhoto(imageRepository, churchImageRepository, lisboa, language("en"), "A hall", 1, NOW);
        TestImages.galleryPhoto(imageRepository, churchImageRepository, lisboa, language("en"), "A park", 0, NOW);
        forget();

        DashboardChurchResponse church = service.findById(lisboa.getId(), Role.CONTRIBUTOR);

        assertThat(church.cover()).isNotNull();
        assertThat(church.cover().translations().getFirst().altText()).isEqualTo("The door");
        assertThat(church.cover().url()).contains("/churches/").endsWith(".webp");
        assertThat(church.gallery())
                .extracting(photo -> photo.translations().getFirst().altText())
                .containsExactly("A park", "A hall");
    }

    @Test
    void aChurchWithoutPhotosHasNoCoverAndAnEmptyGallery() {
        forget();

        DashboardChurchResponse church = service.findById(lisboa.getId(), Role.EDITOR);

        assertThat(church.cover()).isNull();
        assertThat(church.gallery()).isEmpty();
    }

    @Test
    void aChurchInTheTrashOrAnUnknownIdIsNotFound() {
        lisboa.moveToTrash(editor().getId(), NOW);
        forget();

        assertThatThrownBy(() -> service.findById(lisboa.getId(), Role.EDITOR)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.findById(UUID.randomUUID(), Role.EDITOR)).isInstanceOf(ResourceNotFoundException.class);
    }

    private Church newChurch(String slug, String countryCode, String city) {
        Church church = new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, countryCode),
                city, null, NOW);
        church.getTranslations().add(new ChurchTranslation(church, language("en"), "Church in " + city, null, null));
        return church;
    }

    private User editor() {
        return userRepository.save(new User("editor@example.com", "Editor", Role.EDITOR, null, NOW));
    }

    private Language language(String code) {
        return entityManager.getReference(Language.class, code);
    }

    // Writes everything and empties Hibernate's cache, so the service reads from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
