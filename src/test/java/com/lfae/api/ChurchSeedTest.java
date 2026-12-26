package com.lfae.api;

import com.lfae.api.models.dto.ChurchDetailResponse;
import com.lfae.api.models.dto.ChurchSummaryResponse;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.services.CountryNameService;
import com.lfae.api.services.DisplayLanguageResolver;
import com.lfae.api.services.PublicChurchService;
import com.lfae.api.storage.ImageUrls;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** scripts/seed-churches.sql still fits the tables. Against lfae_test; each test rolls back. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PublicChurchService.class, CountryNameService.class, DisplayLanguageResolver.class, ImageUrls.class})
@TestPropertySource(properties = "lfae.images.base-url=https://images.example.org")
class ChurchSeedTest {

    @Autowired
    private PublicChurchService service;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void addsTheChurchesOfTheWebsite() throws IOException {
        runSeed();

        List<ChurchSummaryResponse> churches = service.findAll(null, "en");
        assertThat(churches)
                .extracting(ChurchSummaryResponse::slug)
                .containsExactlyInAnyOrder("madrid", "barcelona", "valencia", "gijon", "solares", "castro-urdiales",
                        "lisbon", "porto", "braga", "aveiro", "torres-vedras", "kleinglattbach", "modena", "milan",
                        "rome");
        assertThat(churches).allSatisfy(church -> {
            assertThat(church.name()).isNotBlank();
            assertThat(church.latitude()).isNotNull();
            assertThat(church.meetings()).singleElement().satisfies(meeting -> {
                assertThat(meeting.type()).isEqualTo("Service");
                assertThat(meeting.weekday()).isEqualTo("sunday");
            });
        });
    }

    @Test
    void keepsAccentsLocalNamesAndTexts() throws IOException {
        runSeed();

        ChurchDetailResponse code = service.findBySlug("torres-vedras", "en");
        assertThat(code.type()).isEqualTo(ChurchType.MISSION_CENTER);
        assertThat(code.name()).isEqualTo("CODE – Torres Vedras");
        assertThat(code.description()).hasSize(1);
        assertThat(code.meetings().getFirst().startTime()).isEqualTo(LocalTime.of(10, 30));
        assertThat(service.findBySlug("lisbon", "en").city()).isEqualTo("Lisbon");
        assertThat(jdbc.queryForObject("select city from churches where slug = 'lisbon'", String.class))
                .isEqualTo("Lisboa");
        assertThat(service.findBySlug("kleinglattbach", "en").address()).startsWith("Adenauerstraße 16");
    }

    @Test
    void neverChangesWhatIsAlreadyThere() throws IOException {
        jdbc.execute("""
                insert into churches (type, slug, country_code, city, created_at, updated_at)
                values ('church', 'madrid', 'ES', 'Typed by hand', now(), now())""");
        jdbc.execute("""
                with type as (insert into meeting_types default values returning id)
                insert into meeting_type_translations (meeting_type_id, language_code, name)
                select id, 'en', 'service' from type""");

        runSeed();
        runSeed();

        assertThat(count("churches")).isEqualTo(15);
        assertThat(count("church_translations")).isEqualTo(14);
        assertThat(count("church_meetings")).isEqualTo(14);
        // It uses the type that was there, whatever its capital letters
        assertThat(count("meeting_types")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select city from churches where slug = 'madrid'", String.class))
                .isEqualTo("Typed by hand");
    }

    private void runSeed() throws IOException {
        jdbc.execute(Files.readString(Path.of("scripts/seed-churches.sql")));
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }
}
