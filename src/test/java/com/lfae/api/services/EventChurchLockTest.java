package com.lfae.api.services;

import com.lfae.api.exceptions.AppException;
import com.lfae.api.models.dto.EventRequest;
import com.lfae.api.models.dto.EventTranslationDto;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.RegistrationStatus;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.CountryRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.TestUsers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Someone moves a church to the trash at the very moment someone else adds an event there. Two real
 * transactions, so the test commits and empties the tables itself.
 */
@SpringBootTest
class EventChurchLockTest {

    @Autowired
    private DashboardEventService eventService;

    @Autowired
    private DashboardChurchService churchService;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private CountryRepository countryRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private Clock clock;

    private UUID userId;
    private UUID churchId;

    @BeforeEach
    void createChurch() {
        emptyTables();
        userId = TestUsers.save(userRepository, clock, Role.EDITOR).getId();
        churchId = churchRepository.save(new Church(ChurchType.CHURCH, "lisboa",
                countryRepository.findById("PT").orElseThrow(), "Lisboa", null, clock.instant())).getId();
    }

    @AfterEach
    void emptyTables() {
        String database = jdbcClient.sql("SELECT current_database()").query(String.class).single();
        assertThat(database).as("EventChurchLockTest only runs on lfae_test").isEqualTo("lfae_test");
        for (String table : List.of("events", "churches", "activity_log", "users")) {
            jdbcClient.sql("DELETE FROM " + table).update();
        }
    }

    @Test
    void anEventWaitsForTheChurchBeingTrashedAndIsThenRefused() {
        CompletableFuture<?> adding = transactionTemplate.execute(status -> {
            churchService.moveToTrash(userId, churchId);
            churchRepository.flush();
            CompletableFuture<?> other = CompletableFuture.runAsync(this::addEvent);
            assertWaiting(other);
            return other;
        });

        assertThatThrownBy(() -> adding.get(10, TimeUnit.SECONDS)).cause()
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo("UNKNOWN_CHURCH"));
    }

    @Test
    void trashingAChurchWaitsForTheEventBeingAddedAndIsThenRefused() {
        CompletableFuture<?> trashing = transactionTemplate.execute(status -> {
            addEvent();
            CompletableFuture<?> other = CompletableFuture.runAsync(() -> churchService.moveToTrash(userId, churchId));
            assertWaiting(other);
            return other;
        });

        assertThatThrownBy(() -> trashing.get(10, TimeUnit.SECONDS)).cause()
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo("CHURCH_HAS_EVENTS"));
    }

    private void addEvent() {
        // Far away: this test runs with the real clock
        eventService.create(userId, new EventRequest("conference", LocalDate.parse("2099-07-10"), null, null, null, churchId, null,
                RegistrationStatus.COMING_SOON, null, List.of(new EventTranslationDto("en", "Conference", null, null, null)), null));
    }

    private static void assertWaiting(CompletableFuture<?> other) {
        assertThatThrownBy(() -> other.get(700, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
    }
}
