package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Consent;
import com.lfae.api.models.entities.ConsentPurpose;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Consents against the real V4_2 table. Against lfae_test; each test rolls back. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ConsentRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    @Autowired
    private ConsentRepository consentRepository;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcClient jdbcClient;

    private UUID editorId;

    private Church church;

    @BeforeEach
    void createAnEditorAndAChurch() {
        editorId = userRepository.save(new User("editor@example.com", "Editor", Role.EDITOR, null, NOW)).getId();
        Country portugal = entityManager.getReference(Country.class, "PT");
        church = churchRepository.save(new Church(ChurchType.CHURCH, "lisboa", portugal, "Lisboa", editorId, NOW));
    }

    @Test
    void aChurchContactConsentIsSavedWithItsPurpose() {
        Consent consent = Consent.forChurchContact(church, LocalDate.of(2026, 11, 1),
                " Consent given before the website ", editorId, NOW);
        UUID id = consentRepository.saveAndFlush(consent).getId();
        entityManager.clear();

        Consent found = consentRepository.findById(id).orElseThrow();
        String storedPurpose = jdbcClient.sql("select purpose from consents where id = ?")
                .param(id)
                .query(String.class)
                .single();

        assertThat(found.getPurpose()).isEqualTo(ConsentPurpose.CHURCH_CONTACT);
        assertThat(storedPurpose).isEqualTo("church_contact");
        assertThat(found.getGivenAt()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(found.getNote()).isEqualTo("Consent given before the website");
        assertThat(found.isWithdrawn()).isFalse();
    }

    @Test
    void theNewestConsentIsTheOneThatCounts() {
        consentRepository.save(Consent.forChurchContact(church, LocalDate.of(2026, 11, 1), "Old email", editorId, NOW));
        Instant later = NOW.plusSeconds(3600);
        consentRepository.save(Consent.forChurchContact(church, LocalDate.of(2026, 12, 14), "New email", editorId, later));
        entityManager.flush();
        entityManager.clear();

        Consent latest = consentRepository.findFirstByChurch_IdOrderByRecordedAtDesc(church.getId()).orElseThrow();

        assertThat(latest.getNote()).isEqualTo("New email");
    }

    @Test
    void withdrawingKeepsTheRowAndSaysWhoAndWhen() {
        Consent consent = consentRepository.save(
                Consent.forChurchContact(church, LocalDate.of(2026, 11, 1), "Signed form", editorId, NOW));
        Instant later = NOW.plusSeconds(60);
        consent.withdraw(editorId, later);
        UUID id = consentRepository.saveAndFlush(consent).getId();
        entityManager.clear();

        Consent found = consentRepository.findById(id).orElseThrow();

        assertThat(found.isWithdrawn()).isTrue();
        assertThat(found.getWithdrawnAt()).isEqualTo(later);
        assertThat(found.getWithdrawnBy()).isEqualTo(editorId);
    }

    @Test
    void aChurchWithoutConsentsHasNoCurrentOne() {
        assertThat(consentRepository.findFirstByChurch_IdOrderByRecordedAtDesc(church.getId())).isEmpty();
    }
}
