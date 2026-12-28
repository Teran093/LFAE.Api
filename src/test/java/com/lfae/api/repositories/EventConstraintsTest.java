package com.lfae.api.repositories;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The rules of the V5_0 tables. Plain SQL, so nothing in Java can hide a missing one.
 * Against lfae_test; each test rolls back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EventConstraintsTest {

    private static final UUID EVENT = UUID.randomUUID();
    private static final UUID CHURCH = UUID.randomUUID();

    @Autowired
    private JdbcClient jdbcClient;

    /** One day in a rented place, with nothing optional; and a church to move it to. */
    @BeforeEach
    void createAnEvent() {
        jdbcClient.sql("""
                        INSERT INTO churches (id, type, slug, country_code, city, created_at, updated_at)
                        VALUES (?, 'church', 'porto', 'PT', 'Porto', now(), now())""")
                .param(CHURCH).update();
        insertEvent(EVENT, "conference");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            slug = 'Spanish Conference'                                          | chk_events_slug_format
            slug = '-conference'                                                 | chk_events_slug_format
            end_date = '2027-07-09'                                              | chk_events_end_date
            end_date = '2027-07-10'                                              | chk_events_end_date
            end_time = '20:00'                                                   | chk_events_end_time_needs_start
            start_time = '20:00', end_time = '19:00'                             | chk_events_one_day_times
            start_time = '20:00', end_time = '20:00'                             | chk_events_one_day_times
            city = NULL, country_code = NULL                                     | chk_events_place
            country_code = NULL                                                  | chk_events_place
            city = NULL                                                          | chk_events_place
            church_id = (SELECT id FROM churches)                                | chk_events_place
            church_id = (SELECT id FROM churches), city = NULL                   | chk_events_place
            church_id = (SELECT id FROM churches), city = NULL, country_code = NULL, venue = 'Hall'       | chk_events_place
            church_id = (SELECT id FROM churches), city = NULL, country_code = NULL, address = 'Rua 1'    | chk_events_place
            church_id = (SELECT id FROM churches), city = NULL, country_code = NULL, latitude = 1, longitude = 1 | chk_events_place
            city = ' '                                                           | chk_events_city_not_empty
            venue = ' '                                                          | chk_events_venue_not_empty
            address = ' '                                                        | chk_events_address_not_empty
            latitude = 40                                                        | chk_events_position_both_or_neither
            latitude = 91, longitude = 0                                         | chk_events_latitude_range
            latitude = 0, longitude = 181                                        | chk_events_longitude_range
            registration = 'maybe'                                               | chk_events_registration
            registration = 'open'                                                | chk_events_open_needs_url
            registration = 'not_needed', registration_url = 'https://example.org' | chk_events_not_needed_has_no_url
            registration_url = 'http://example.org'                              | chk_events_registration_url_https
            registration_url = 'javascript:alert(1)'                             | chk_events_registration_url_https
            deleted_at = now()                                                   | chk_events_trash_both_or_neither
            """)
    void theDatabaseRefuses(String change, String constraint) {
        assertThatThrownBy(() -> update(change))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining('"' + constraint + '"');
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            church_id = (SELECT id FROM churches), city = NULL, country_code = NULL
            venue = 'Hall', address = 'Rua 1', latitude = 41.1, longitude = -8.6
            end_date = '2027-07-12', start_time = '20:00', end_time = '13:00'
            start_time = '20:00'
            start_time = '10:00', end_time = '13:00'
            registration = 'open', registration_url = 'https://example.org/form'
            registration = 'closed', registration_url = 'https://example.org/form'
            registration = 'not_needed'
            """)
    void theDatabaseAccepts(String change) {
        assertThatCode(() -> update(change)).doesNotThrowAnyException();
    }

    @Test
    void twoEventsCantShareASlug() {
        assertThatThrownBy(() -> insertEvent(UUID.randomUUID(), "conference"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_events_slug");
    }

    @Test
    void aChurchWithEventsCantBeDeleted() {
        update("church_id = (SELECT id FROM churches), city = NULL, country_code = NULL");

        assertThatThrownBy(() -> jdbcClient.sql("DELETE FROM churches WHERE id = ?").param(CHURCH).update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_events_church");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            NULL, NULL, NULL, NULL   | chk_event_trans_not_blank
            ' ', NULL, NULL, NULL    | chk_event_trans_title_not_empty
            NULL, ' ', NULL, NULL    | chk_event_trans_summary_not_empty
            NULL, NULL, ' ', NULL    | chk_event_trans_description_length
            NULL, NULL, repeat('a', 4001), NULL | chk_event_trans_description_length
            NULL, NULL, NULL, ' '    | chk_event_trans_city_not_empty
            """)
    void theDatabaseRefusesTexts(String texts, String constraint) {
        assertThatThrownBy(() -> insertTexts(texts))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining('"' + constraint + '"');
    }

    @Test
    void anEventHasOneRowPerLanguage() {
        insertTexts("'Conference', NULL, NULL, NULL");

        assertThatThrownBy(() -> insertTexts("'Again', NULL, NULL, NULL"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_event_translation");
    }

    private void update(String change) {
        jdbcClient.sql("UPDATE events SET " + change + " WHERE id = ?").param(EVENT).update();
    }

    private void insertEvent(UUID id, String slug) {
        jdbcClient.sql("""
                        INSERT INTO events (id, slug, start_date, country_code, city, registration, created_at, updated_at)
                        VALUES (?, ?, '2027-07-10', 'ES', 'Madrid', 'coming_soon', now(), now())""")
                .param(id).param(slug).update();
    }

    private void insertTexts(String texts) {
        jdbcClient.sql("INSERT INTO event_translations (event_id, language_code, title, summary, description, city)"
                        + " VALUES (?, 'en', " + texts + ")")
                .param(EVENT).update();
    }
}
