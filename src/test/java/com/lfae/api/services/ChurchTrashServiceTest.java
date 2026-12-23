package com.lfae.api.services;

import com.lfae.api.config.ClockConfig;
import com.lfae.api.models.dto.TrashedChurchResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.TestUsers;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The churches' trash as owners see it. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ChurchTrashService.class, CountryNameService.class, DisplayLanguageResolver.class, ClockConfig.class})
class ChurchTrashServiceTest {

    private static final Instant CREATED = Instant.parse("2026-11-01T10:00:00Z");

    @Autowired
    private ChurchTrashService service;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Clock clock;

    private User editor;

    @BeforeEach
    void createEditor() {
        editor = TestUsers.save(userRepository, clock, Role.EDITOR);
    }

    @Test
    void theTrashListsOnlyTrashedChurchesTheNextToGoFirst() {
        church("lisboa", "PT", "Church in Lisbon", null);
        UUID porto = church("porto", "PT", "Church in Porto", Instant.parse("2026-12-10T10:00:00Z"));
        UUID madrid = church("madrid", "ES", "Church in Madrid", Instant.parse("2026-12-01T10:00:00Z"));
        forget();

        List<TrashedChurchResponse> trash = service.findAll("es");

        assertThat(trash).extracting(TrashedChurchResponse::id).containsExactly(madrid, porto);
        TrashedChurchResponse first = trash.getFirst();
        assertThat(first.slug()).isEqualTo("madrid");
        assertThat(first.name()).isEqualTo("Church in Madrid");
        assertThat(first.city()).isEqualTo("madrid");
        // The country in the dashboard's language
        assertThat(first.country().name()).isEqualTo("España");
        assertThat(first.deletedAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
        assertThat(first.deletedByName()).isEqualTo(editor.getDisplayName());
        // 90 days after it was trashed
        assertThat(first.purgeAt()).isEqualTo(Instant.parse("2027-03-01T10:00:00Z"));
    }

    @Test
    void anEmptyTrashIsAnEmptyList() {
        church("lisboa", "PT", "Church in Lisbon", null);
        forget();

        assertThat(service.findAll("en")).isEmpty();
    }

    // trashedAt null keeps it out of the trash
    private UUID church(String slug, String countryCode, String englishName, Instant trashedAt) {
        Church church = new Church(ChurchType.CHURCH, slug, entityManager.getReference(Country.class, countryCode),
                slug, null, CREATED);
        church.getTranslations().add(new ChurchTranslation(church, entityManager.getReference(Language.class, "en"),
                englishName, null, null));
        if (trashedAt != null) {
            church.moveToTrash(editor.getId(), trashedAt);
        }
        return churchRepository.save(church).getId();
    }

    // Writes everything and empties Hibernate's cache, so the next read comes from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
