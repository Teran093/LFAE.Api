package com.lfae.api.services;

import com.lfae.api.config.ClockConfig;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.ChurchReferenceResponse;
import com.lfae.api.models.dto.CountryTranslationResponse;
import com.lfae.api.models.dto.DashboardCountryResponse;
import com.lfae.api.models.dto.DashboardCountrySummaryResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The dashboard's countries, built from the seed plus a few churches: names, counts and the churches in each. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DashboardCountryService.class, DisplayLanguageResolver.class, ClockConfig.class})
class DashboardCountryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    @Autowired
    private DashboardCountryService service;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcClient jdbcClient;

    // Two churches in Portugal, one of them in the trash, and one in Spain
    @BeforeEach
    void createChurches() {
        church("porto", "PT", "Porto", "Church in Porto");
        Church lisboa = church("lisboa", "PT", "Lisboa", "Church in Lisbon");
        church("madrid", "ES", "Madrid", null);

        User editor = userRepository.save(new User("editor@example.com", "Editor", Role.EDITOR, null, NOW));
        lisboa.moveToTrash(editor.getId(), NOW);
        flushAndClear();
    }

    @Test
    void listsEveryCountryByNameWithItsChurchCountTrashIncluded() {
        List<DashboardCountrySummaryResponse> countries = service.findAll("en");

        assertThat(countries).extracting(DashboardCountrySummaryResponse::name)
                .containsExactly("France", "Germany", "Italy", "Portugal", "Spain", "United Kingdom");
        assertThat(countries).extracting(DashboardCountrySummaryResponse::churchCount)
                .containsExactly(0L, 0L, 0L, 2L, 1L, 0L);
    }

    @Test
    void namesTheListInAnExistingLanguageEvenIfInactive() {
        // German is off in the seed, but the dashboard may review content in it
        assertThat(service.findAll("de")).extracting(DashboardCountrySummaryResponse::name)
                .containsExactly("Deutschland", "Frankreich", "Italien", "Portugal", "Spanien", "Vereinigtes Königreich");
    }

    @Test
    void givesEveryNameDefaultLanguageFirst() {
        DashboardCountrySummaryResponse germany = service.findAll("en").get(1);

        assertThat(germany.translations()).hasSize(6);
        assertThat(germany.translations().getFirst()).isEqualTo(new CountryTranslationResponse("en", "Germany"));
    }

    @Test
    void fallsBackToTheDefaultNameAndThenToTheCode() {
        jdbcClient.sql("delete from country_translations where country_code = 'FR' and language_code = 'de'").update();
        jdbcClient.sql("insert into countries (code) values ('BE')").update();

        List<String> names = service.findAll("de").stream().map(DashboardCountrySummaryResponse::name).toList();

        assertThat(names).contains("France", "BE");
    }

    @Test
    void findsOneCountryWithItsChurchesTrashIncludedInAnyCase() {
        DashboardCountryResponse portugal = service.findByCode(" pt ");

        assertThat(portugal.code()).isEqualTo("PT");
        assertThat(portugal.translations()).first().isEqualTo(new CountryTranslationResponse("en", "Portugal"));
        assertThat(portugal.usedBy()).extracting(ChurchReferenceResponse::name)
                .containsExactly("Church in Lisbon", "Church in Porto");
    }

    @Test
    void namesAChurchWithoutANameByItsCity() {
        assertThat(service.findByCode("ES").usedBy()).extracting(ChurchReferenceResponse::name)
                .containsExactly("Madrid");
    }

    @Test
    void anUnknownCodeIsNotFound() {
        assertThatThrownBy(() -> service.findByCode("BE")).isInstanceOf(ResourceNotFoundException.class);
    }

    private Church church(String slug, String countryCode, String city, String englishName) {
        Church church = new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, countryCode),
                city, null, NOW);
        if (englishName != null) {
            church.getTranslations().add(new ChurchTranslation(church, entityManager.getReference(Language.class, "en"),
                    englishName, null, null));
        }
        return churchRepository.save(church);
    }

    // Writes everything and empties Hibernate's cache, so the service reads from the tables
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
