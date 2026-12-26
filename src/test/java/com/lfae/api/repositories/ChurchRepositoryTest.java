package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Church entity against the real V4_0 tables: what Java saves is what it reads back.
 * Against lfae_test; each test rolls back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ChurchRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void aChurchIsSavedWithItsTranslations() {
        Church church = newChurch("lisboa", "PT", "Lisboa");
        church.getTranslations().add(new ChurchTranslation(church, language("en"), "Church in Lisbon", "Lisbon", null));
        church.getTranslations().add(new ChurchTranslation(church, language("fr"), null, "Lisbonne", null));
        church.setPosition(new BigDecimal("38.722252"), new BigDecimal("-9.139337"));
        saveAndForget(church);

        Church found = churchRepository.findBySlugAndDeletedAtIsNull("lisboa").orElseThrow();

        assertThat(found.getType()).isEqualTo(ChurchType.CHURCH);
        assertThat(found.getCountry().getCode()).isEqualTo("PT");
        assertThat(found.getLatitude()).isEqualByComparingTo("38.722252");
        assertThat(found.getTranslations()).hasSize(2);
    }

    @Test
    void savingAChurchWritesOnlyWhatChanged() {
        UUID id = saveAndForget(newChurch("lisboa", "PT", "Lisboa"));
        // A photo upload has read the church when someone saves its form
        Church readBefore = churchRepository.findById(id).orElseThrow();
        jdbcClient.sql("update churches set city = 'Lisboa norte' where id = ?").param(id).update();

        readBefore.setUpdatedAt(NOW.plusSeconds(60));
        entityManager.flush();
        entityManager.clear();

        assertThat(churchRepository.findById(id).orElseThrow().getCity()).isEqualTo("Lisboa norte");
    }

    @Test
    void aMissionCenterKeepsItsType() {
        Church church = new Church(ChurchType.MISSION_CENTER, "code-torres-vedras", country("PT"), "Torres Vedras", null, NOW);
        saveAndForget(church);

        Church found = churchRepository.findBySlugAndDeletedAtIsNull("code-torres-vedras").orElseThrow();

        assertThat(found.getType()).isEqualTo(ChurchType.MISSION_CENTER);
    }

    @Test
    void aDescriptionKeepsItsParagraphs() {
        Church church = newChurch("porto", "PT", "Porto");
        String description = "  First paragraph.\n\nSecond paragraph.  ";
        church.getTranslations().add(new ChurchTranslation(church, language("es"), null, null, description));
        UUID id = saveAndForget(church);

        ChurchTranslation found = churchRepository.findById(id).orElseThrow().getTranslations().getFirst();

        assertThat(found.getDescription()).isEqualTo("First paragraph.\n\nSecond paragraph.");
        assertThat(found.getName()).isNull();
    }

    @Test
    void removingATranslationDeletesItsRow() {
        Church church = newChurch("sevilla", "ES", "Sevilla");
        church.getTranslations().add(new ChurchTranslation(church, language("en"), "Church in Seville", "Seville", null));
        church.getTranslations().add(new ChurchTranslation(church, language("de"), null, "Sevilla", null));
        UUID id = saveAndForget(church);

        Church saved = churchRepository.findById(id).orElseThrow();
        saved.getTranslations().removeIf(translation -> translation.getLanguage().getCode().equals("de"));
        saveAndForget(saved);

        assertThat(churchRepository.findById(id).orElseThrow().getTranslations()).hasSize(1);
    }

    @Test
    void aChurchInTheTrashIsHiddenButKeepsItsSlug() {
        Church church = newChurch("madrid-centro", "ES", "Madrid");
        UUID editorId = userRepository.save(new User("editor@example.com", "Editor", Role.EDITOR, null, NOW)).getId();
        church.moveToTrash(editorId, NOW);
        saveAndForget(church);

        assertThat(churchRepository.findBySlugAndDeletedAtIsNull("madrid-centro")).isEmpty();
        assertThat(churchRepository.existsBySlug("madrid-centro")).isTrue();
    }

    @Test
    void aSlugFindsTheChurchUsingIt() {
        UUID id = saveAndForget(newChurch("gijon", "ES", "Gijón"));

        assertThat(churchRepository.findBySlug("gijon")).map(Church::getId).contains(id);
        assertThat(churchRepository.findBySlug("not-a-church")).isEmpty();
    }

    @Test
    void blankContactFieldsAreStoredEmptyAndTheEmailLowercase() {
        Church church = newChurch("porto", "PT", "  Porto ");
        church.setContact("  ", "Pastor@Example.org ", "");
        church.setAddress(" ");
        UUID id = saveAndForget(church);

        Church found = churchRepository.findById(id).orElseThrow();

        assertThat(found.getCity()).isEqualTo("Porto");
        assertThat(found.getContactName()).isNull();
        assertThat(found.getContactEmail()).isEqualTo("pastor@example.org");
        assertThat(found.getContactPhone()).isNull();
        assertThat(found.getAddress()).isNull();
    }

    private Church newChurch(String slug, String countryCode, String city) {
        return new Church(ChurchType.CHURCH, slug, country(countryCode), city, null, NOW);
    }

    private Country country(String code) {
        return entityManager.getReference(Country.class, code);
    }

    private Language language(String code) {
        return entityManager.getReference(Language.class, code);
    }

    // Writes to the database and empties Hibernate's cache, so the next read really comes from the tables
    private UUID saveAndForget(Church church) {
        Church saved = churchRepository.saveAndFlush(church);
        entityManager.clear();
        return saved.getId();
    }
}
