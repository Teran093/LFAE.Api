package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.models.dto.ChurchContactRequest;
import com.lfae.api.models.dto.ChurchRequest;
import com.lfae.api.models.dto.ChurchTranslationRequest;
import com.lfae.api.models.dto.NewConsentRequest;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Consent;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ConsentRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.ImageTestBeans;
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

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** When a church's contact needs a new consent, tested by saving the whole form as the dashboard does. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DashboardChurchService.class, EventDays.class, ChurchContactService.class, ChurchMeetingService.class, CountryNameService.class, DisplayLanguageResolver.class, ImageTestBeans.class})
class ChurchContactServiceTest {

    // 23:30 UTC is already the 21st in Madrid
    private static final Instant NOW = Instant.parse("2026-12-20T23:30:00Z");
    private static final Instant BEFORE = Instant.parse("2026-12-01T10:00:00Z");
    private static final String EMAIL = "ana@example.com";
    private static final String PHONE = "+351 912 345 678";
    private static final NewConsentRequest CONSENT = new NewConsentRequest(LocalDate.of(2026, 12, 15), "Signed form");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private DashboardChurchService service;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private ConsentRepository consentRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Clock clock;

    private UUID editorId;

    @BeforeEach
    void createEditor() {
        editorId = TestUsers.save(userRepository, clock, Role.EDITOR).getId();
    }

    @Test
    void aNewChurchSavesItsContactWithTheConsent() {
        UUID id = service.create(editorId, form(new ChurchContactRequest("Ana", EMAIL, PHONE, CONSENT))).id();
        forget();

        assertContact(id, "Ana", EMAIL, PHONE);
        assertThat(consents()).singleElement().satisfies(consent -> {
            assertThat(consent.getChurch().getId()).isEqualTo(id);
            assertThat(consent.getGivenAt()).isEqualTo(CONSENT.givenAt());
            assertThat(consent.getNote()).isEqualTo("Signed form");
            assertThat(consent.getRecordedBy()).isEqualTo(editorId);
            assertThat(consent.getRecordedAt()).isEqualTo(NOW);
            assertThat(consent.isWithdrawn()).isFalse();
        });
    }

    @Test
    void aContactWithoutConsentIsRefusedAndNothingIsSaved() {
        assertRefused("CONTACT_CONSENT_REQUIRED",
                () -> service.create(editorId, form(new ChurchContactRequest("Ana", EMAIL, null, null))));
        assertThat(churchRepository.findAll()).isEmpty();

        UUID id = churchWithoutContact();
        assertRefused("CONTACT_CONSENT_REQUIRED",
                () -> service.update(editorId, id, form(new ChurchContactRequest("Ana", EMAIL, null, null), versionOf(id))));
        forget();

        assertContact(id, null, null, null);
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void aNewEmailOrPhoneNeedsItsOwnConsent() {
        UUID id = churchWithContact(EMAIL, null);

        assertRefused("CONTACT_CONSENT_REQUIRED", () -> save(id, "Ana", "other@example.com", null, null));
        assertRefused("CONTACT_CONSENT_REQUIRED", () -> save(id, "Ana", EMAIL, PHONE, null));

        save(id, "Ana", EMAIL, PHONE, CONSENT);

        assertContact(id, "Ana", EMAIL, PHONE);
        assertThat(consents()).extracting(Consent::getNote).containsExactly("First consent", "Signed form");
        // The old one ended now, without being withdrawn: nobody withdrew it
        assertThat(consents().getFirst().getEndedAt()).isEqualTo(NOW);
        assertThat(consents().getLast().hasEnded()).isFalse();
        assertThat(consents()).noneMatch(Consent::isWithdrawn);
    }

    @Test
    void fixingTheNameOrPublishingLessKeepsTheConsent() {
        UUID id = churchWithContact(EMAIL, PHONE);

        save(id, "Ana María", EMAIL, "+351912345678", null);
        assertContact(id, "Ana María", EMAIL, "+351912345678");

        save(id, "Ana María", EMAIL, null, null);
        assertContact(id, "Ana María", EMAIL, null);

        assertThat(consents()).singleElement().satisfies(consent -> assertThat(consent.isWithdrawn()).isFalse());
    }

    @Test
    void anotherPersonWithTheSameEmailCanBringANewConsent() {
        UUID id = churchWithContact(EMAIL, null);

        save(id, "Rui", EMAIL, null, CONSENT);

        assertContact(id, "Rui", EMAIL, null);
        assertThat(consents()).hasSize(2);
    }

    @Test
    void removingTheContactDeletesItsDataAndWithdrawsTheConsent() {
        UUID id = churchWithContact(EMAIL, PHONE);

        service.update(editorId, id, form(null, versionOf(id)));
        forget();

        assertContact(id, null, null, null);
        assertThat(consents()).singleElement().satisfies(consent -> {
            assertThat(consent.getWithdrawnAt()).isEqualTo(NOW);
            assertThat(consent.getWithdrawnBy()).isEqualTo(editorId);
            assertThat(consent.getEndedAt()).isEqualTo(NOW);
        });
        // The log says the church was edited, never whose contact it was
        assertThat(activityLogRepository.findAll()).singleElement()
                .satisfies(line -> assertThat(line.getTargetName()).isEqualTo("Church in Lisbon"));

        // The same person again: the withdrawn consent no longer counts
        assertRefused("CONTACT_CONSENT_REQUIRED", () -> save(id, "Ana", EMAIL, PHONE, null));
    }

    @Test
    void savingTheSameContactChangesNothing() {
        UUID id = churchWithContact(EMAIL, PHONE);

        save(id, "Ana", EMAIL, PHONE, null);

        assertThat(churchRepository.findById(id).orElseThrow().getUpdatedAt()).isEqualTo(BEFORE);
        assertThat(consents()).hasSize(1);
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void aConsentGivenTomorrowIsRefusedButTodayIsFine() {
        UUID id = churchWithoutContact();
        NewConsentRequest tomorrow = new NewConsentRequest(LocalDate.of(2026, 12, 22), "Signed form");
        NewConsentRequest today = new NewConsentRequest(LocalDate.of(2026, 12, 21), "Signed form");

        assertRefused("CONSENT_DATE_IN_FUTURE", () -> save(id, "Ana", EMAIL, null, tomorrow));
        save(id, "Ana", EMAIL, null, today);

        assertContact(id, "Ana", EMAIL, null);
    }

    private void save(UUID id, String name, String email, String phone, NewConsentRequest consent) {
        service.update(editorId, id, form(new ChurchContactRequest(name, email, phone, consent), versionOf(id)));
        forget();
    }

    // Saved through the service and then dated earlier, so a test can see whether it was edited
    private UUID churchWithoutContact() {
        UUID id = service.create(editorId, form(null)).id();
        return datedBefore(id);
    }

    private UUID churchWithContact(String email, String phone) {
        UUID id = churchWithoutContact();
        Church church = churchRepository.findById(id).orElseThrow();
        church.setContact("Ana", email, phone);
        consentRepository.save(Consent.forChurchContact(church, LocalDate.of(2026, 11, 1), "First consent", editorId, BEFORE));
        forget();
        return id;
    }

    private UUID datedBefore(UUID id) {
        churchRepository.findById(id).orElseThrow().setUpdatedAt(BEFORE);
        forget();
        activityLogRepository.deleteAllInBatch();
        return id;
    }

    // The version the form would have been opened with
    private Integer versionOf(UUID id) {
        return service.findById(id, Role.EDITOR).version();
    }

    private static ChurchRequest form(ChurchContactRequest contact) {
        return form(contact, null);
    }

    private static ChurchRequest form(ChurchContactRequest contact, Integer version) {
        return new ChurchRequest(ChurchType.CHURCH, "lisboa", "PT", "Lisboa", null, null, null,
                List.of(new ChurchTranslationRequest("en", "Church in Lisbon", null, null)), contact, List.of(), version);
    }

    private List<Consent> consents() {
        return consentRepository.findAll().stream()
                .sorted(Comparator.comparing(Consent::getRecordedAt))
                .toList();
    }

    private void assertContact(UUID id, String name, String email, String phone) {
        Church church = churchRepository.findById(id).orElseThrow();
        assertThat(church.getContactName()).isEqualTo(name);
        assertThat(church.getContactEmail()).isEqualTo(email);
        assertThat(church.getContactPhone()).isEqualTo(phone);
    }

    private static void assertRefused(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessValidationException.class,
                ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
    }

    // Writes everything and empties Hibernate's cache, so the next read comes from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
