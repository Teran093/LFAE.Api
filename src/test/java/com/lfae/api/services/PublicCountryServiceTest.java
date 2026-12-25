package com.lfae.api.services;

import com.lfae.api.models.dto.CountryResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The public list built from the seeded countries: the language, the fallbacks and the order. Each test rolls back. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PublicCountryService.class, CountryNameService.class, DisplayLanguageResolver.class})
class PublicCountryServiceTest {

    @Autowired
    private PublicCountryService service;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void activateSpanish() {
        // Only English is active in the seed; German stays off, to check an inactive language too
        jdbcClient.sql("update languages set active = true where code = 'es'").update();
    }

    @Test
    void namesAndSortsInTheRequestedLanguage() {
        assertThat(names(service.findAll("es")))
                .containsExactly("Alemania", "España", "Francia", "Italia", "Portugal", "Reino Unido");
    }

    @Test
    void readsTheDefaultLanguageWhenNoneIsGivenOrItIsInactive() {
        List<String> english = List.of("France", "Germany", "Italy", "Portugal", "Spain", "United Kingdom");

        assertThat(names(service.findAll(null))).isEqualTo(english);
        assertThat(names(service.findAll("de"))).isEqualTo(english);
        assertThat(names(service.findAll("xx"))).isEqualTo(english);
    }

    @Test
    void keepsTheCodeWithEachName() {
        assertThat(service.findAll("es")).first().isEqualTo(new CountryResponse("DE", "Alemania"));
    }

    @Test
    void fallsBackToTheDefaultNameWhereTheLanguageHasNone() {
        jdbcClient.sql("delete from country_translations where country_code = 'GB' and language_code = 'es'").update();

        // Sorted by the name shown, so "United Kingdom" lands after "Portugal"
        assertThat(names(service.findAll("es")))
                .containsExactly("Alemania", "España", "Francia", "Italia", "Portugal", "United Kingdom");
    }

    @Test
    void showsTheCodeForACountryWithNoNameAtAll() {
        jdbcClient.sql("insert into countries (code) values ('BE')").update();

        assertThat(service.findAll("es")).contains(new CountryResponse("BE", "BE"));
    }

    private static List<String> names(List<CountryResponse> countries) {
        return countries.stream().map(CountryResponse::name).toList();
    }
}
