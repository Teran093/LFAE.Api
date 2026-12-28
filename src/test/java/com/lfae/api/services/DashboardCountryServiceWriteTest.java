package com.lfae.api.services;

import com.lfae.api.exceptions.AppException;
import com.lfae.api.models.dto.CountryNamesRequest;
import com.lfae.api.models.dto.CountryRequest;
import com.lfae.api.models.dto.CountryTranslationRequest;
import com.lfae.api.models.dto.CountryTranslationResponse;
import com.lfae.api.models.dto.DashboardCountryResponse;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.CountryRepository;
import com.lfae.api.repositories.UserRepository;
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

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Adding, renaming and deleting countries: the checks, what gets saved and the log lines. Against lfae_test; each test rolls back. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DashboardCountryService.class, DisplayLanguageResolver.class})
class DashboardCountryServiceWriteTest {

    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private DashboardCountryService service;

    @Autowired
    private CountryRepository countryRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private Clock clock;

    private UUID ownerId;

    @BeforeEach
    void createOwner() {
        ownerId = TestUsers.save(userRepository, clock, Role.OWNER).getId();
        activityLogRepository.deleteAllInBatch();
    }

    @Test
    void addsACountryWithItsNamesAndLogsIt() {
        DashboardCountryResponse created = service.create(ownerId,
                request("BE", "es", "Bélgica", "en", "Belgium", "fr", null));
        forget();

        assertThat(created.code()).isEqualTo("BE");
        assertThat(created.usedBy()).isEmpty();
        // Read back from the tables: the default language first, the empty French name skipped
        assertThat(service.findByCode("BE").translations()).containsExactly(
                new CountryTranslationResponse("en", "Belgium"),
                new CountryTranslationResponse("es", "Bélgica"));

        List<ActivityLog> lines = activityLogRepository.findAll();
        assertThat(lines).hasSize(1);
        ActivityLog line = lines.getFirst();
        assertThat(line.getAction()).isEqualTo(ActivityAction.CREATE);
        assertThat(line.getUserId()).isEqualTo(ownerId);
        assertThat(line.getTargetType()).isEqualTo("country");
        assertThat(line.getTargetId()).isEqualTo("BE");
        assertThat(line.getTargetName()).isEqualTo("Belgium");
        assertThat(line.getOccurredAt()).isEqualTo(NOW);
    }

    @Test
    void acceptsAnInactiveLanguage() {
        // German is off in the seed: names can be written before it goes live
        service.create(ownerId, request("AT", "en", "Austria", "de", "Österreich"));

        assertThat(countryRepository.existsById("AT")).isTrue();
    }

    @Test
    void onlyAcceptsCodesThatIsoAssigns() {
        // XK (Kosovo) is used by some systems, but ISO 3166-1 hasn't assigned it
        assertRefused("UNKNOWN_COUNTRY_CODE", () -> service.create(ownerId, request("XK", "en", "Kosovo")));
        assertRefused("UNKNOWN_COUNTRY_CODE", () -> service.create(ownerId, request("ZZ", "en", "Nowhere")));
    }

    @Test
    void aCountryAlreadyAddedIsAConflict() {
        assertRefused("COUNTRY_EXISTS", () -> service.create(ownerId, request("PT", "en", "Portugal again")));
    }

    @Test
    void needsANameInTheDefaultLanguage() {
        assertRefused("COUNTRY_NAME_REQUIRED", () -> service.create(ownerId, request("BE", "es", "Bélgica")));
        assertRefused("COUNTRY_NAME_REQUIRED", () -> service.create(ownerId, request("BE", "en", null)));
    }

    @Test
    void aNameAnotherCountryHasInTheSameLanguageIsAConflictIgnoringCase() {
        assertRefused("COUNTRY_NAME_TAKEN", () -> service.create(ownerId, request("BE", "en", "spain")));
        assertRefused("COUNTRY_NAME_TAKEN",
                () -> service.create(ownerId, request("BE", "en", "Belgium", "es", "ESPAÑA")));
    }

    @Test
    void theSameNameInAnotherLanguageIsAllowed() {
        // "Spanien" is Spain's German name, not taken in English
        service.create(ownerId, request("BE", "en", "Spanien"));

        assertThat(countryRepository.existsById("BE")).isTrue();
    }

    @Test
    void refusesALanguageSentTwiceOrUnknown() {
        assertRefused("DUPLICATE_LANGUAGE",
                () -> service.create(ownerId, request("BE", "en", "Belgium", "en", "Belgium")));
        assertRefused("UNKNOWN_LANGUAGE", () -> service.create(ownerId, request("BE", "en", "Belgium", "xx", "X")));
    }

    @Test
    void aRefusedCountryLeavesNothingBehind() {
        assertRefused("COUNTRY_NAME_TAKEN", () -> service.create(ownerId, request("BE", "en", "Belgium", "es", "España")));
        forget();

        assertThat(countryRepository.existsById("BE")).isFalse();
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void renamingEditsTheNamesInPlaceAndLogsIt() {
        // Portugal has a name in each of the six seeded languages: keep two, change one
        service.update(ownerId, "pt", names("en", "Portuguese Republic", "es", "Portugal"));
        forget();

        assertThat(service.findByCode("PT").translations()).containsExactly(
                new CountryTranslationResponse("en", "Portuguese Republic"),
                new CountryTranslationResponse("es", "Portugal"));
        assertOneLine(ActivityAction.UPDATE, "PT", "Portuguese Republic");
    }

    @Test
    void savingTheSameNamesLogsNothing() {
        // Its own names aren't "taken"
        service.update(ownerId, "ES", names("en", "Spain", "es", "España", "pt", "Espanha",
                "fr", "Espagne", "de", "Spanien", "it", "Spagna"));

        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void renamingChecksLikeAdding() {
        assertRefused("COUNTRY_NAME_REQUIRED", () -> service.update(ownerId, "PT", names("es", "Portugal")));
        assertRefused("COUNTRY_NAME_TAKEN", () -> service.update(ownerId, "PT", names("en", "SPAIN")));
        assertRefused("DUPLICATE_LANGUAGE", () -> service.update(ownerId, "PT", names("en", "A", "en", "B")));
        assertRefused("UNKNOWN_LANGUAGE", () -> service.update(ownerId, "PT", names("en", "Portugal", "xx", "X")));
        assertRefused("RESOURCE_NOT_FOUND", () -> service.update(ownerId, "BE", names("en", "Belgium")));
    }

    @Test
    void aRefusedRenameChangesNothing() {
        assertRefused("COUNTRY_NAME_TAKEN",
                () -> service.update(ownerId, "PT", names("en", "Lusitania", "es", "España")));
        forget();

        assertThat(service.findByCode("PT").translations()).first()
                .isEqualTo(new CountryTranslationResponse("en", "Portugal"));
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void deletesACountryWithoutChurchesAndItsNames() {
        service.delete(ownerId, "it");
        forget();

        assertThat(countryRepository.existsById("IT")).isFalse();
        assertThat(jdbcClient.sql("select count(*) from country_translations where country_code = 'IT'")
                .query(Long.class).single()).isZero();
        assertOneLine(ActivityAction.DELETE, "IT", "Italy");
    }

    @Test
    void aCountryWithEventsCantBeDeletedEither() {
        Event event = new Event("conference", LocalDate.parse("2027-07-09"), null, NOW);
        event.setOwnPlace(entityManager.getReference(Country.class, "PT"), "Lisboa", null, null);
        entityManager.persist(event);
        forget();

        assertRefused("COUNTRY_IN_USE", () -> service.delete(ownerId, "PT"));
    }

    @Test
    void aCountryWithChurchesCantBeDeletedEvenIfTheyAreInTheTrash() {
        Church lisboa = churchRepository.save(new Church(ChurchType.CHURCH, "lisboa",
                entityManager.getReference(Country.class, "PT"), "Lisboa", null, NOW));
        lisboa.moveToTrash(ownerId, NOW);
        forget();

        assertRefused("COUNTRY_IN_USE", () -> service.delete(ownerId, "PT"));
        assertThat(countryRepository.existsById("PT")).isTrue();
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void deletingLogsAnotherNameWhenTheDefaultOneIsMissing() {
        jdbcClient.sql("insert into countries (code) values ('BE')").update();
        jdbcClient.sql("insert into country_translations (country_code, language_code, name) values ('BE', 'es', 'Bélgica')").update();
        jdbcClient.sql("insert into countries (code) values ('AT')").update();

        service.delete(ownerId, "BE");
        assertOneLine(ActivityAction.DELETE, "BE", "Bélgica");

        activityLogRepository.deleteAllInBatch();
        // No name at all: the code stands in, rather than blocking the delete
        service.delete(ownerId, "AT");
        assertOneLine(ActivityAction.DELETE, "AT", "AT");
    }

    @Test
    void deletingAnUnknownCountryIsNotFound() {
        assertRefused("RESOURCE_NOT_FOUND", () -> service.delete(ownerId, "BE"));
    }

    @Test
    void offersTheIsoCodesNotAddedYetSorted() {
        List<String> available = service.findAvailableCodes();

        assertThat(available).contains("AT", "BE").doesNotContain("PT", "ES", "XK");
        assertThat(available).isSorted();
        assertThat(available).hasSize(249 - 6);
    }

    // Pairs of language and name: request("BE", "en", "Belgium", "es", "Bélgica")
    private static CountryRequest request(String code, String... pairs) {
        List<CountryTranslationRequest> names = new ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2) {
            names.add(new CountryTranslationRequest(pairs[i], pairs[i + 1]));
        }
        return new CountryRequest(code, names);
    }

    private static CountryNamesRequest names(String... pairs) {
        return new CountryNamesRequest(request("XX", pairs).translations());
    }

    private void assertOneLine(ActivityAction action, String code, String name) {
        List<ActivityLog> lines = activityLogRepository.findAll();
        assertThat(lines).hasSize(1);
        ActivityLog line = lines.getFirst();
        assertThat(line.getAction()).isEqualTo(action);
        assertThat(line.getUserId()).isEqualTo(ownerId);
        assertThat(line.getTargetType()).isEqualTo("country");
        assertThat(line.getTargetId()).isEqualTo(code);
        assertThat(line.getTargetName()).isEqualTo(name);
        assertThat(line.getOccurredAt()).isEqualTo(NOW);
    }

    private static void assertRefused(String code, Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
    }

    // Writes everything and empties Hibernate's cache, so the next read comes from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
