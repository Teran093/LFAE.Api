package com.lfae.api.controllers;

import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Event;
import com.lfae.api.models.entities.EventTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.RegistrationStatus;
import com.lfae.api.repositories.EventRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The events' JSON as the website receives it: field names, formats and status codes. The rules are in the service test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EventControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-28T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private EntityManager entityManager;

    // Far away: these tests run with the real clock
    @BeforeEach
    void createAnEvent() {
        Event event = new Event("conference", LocalDate.parse("2099-07-10"), null, NOW);
        event.setDates(LocalDate.parse("2099-07-10"), LocalDate.parse("2099-07-12"), LocalTime.of(20, 0), LocalTime.of(13, 0));
        event.setOwnPlace(entityManager.getReference(Country.class, "ES"), "Madrid", "Hotel Example", null);
        event.setRegistration(RegistrationStatus.COMING_SOON, null);
        event.setPublished(true);
        event.getTranslations().add(new EventTranslation(event, entityManager.getReference(Language.class, "en"),
                "Conference", "Three days.", "One.\n\nTwo.", null));
        eventRepository.save(event);
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void theListSendsTheFieldsTheWebsiteReads() throws Exception {
        mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].slug").value("conference"))
                .andExpect(jsonPath("$[0].title").value("Conference"))
                .andExpect(jsonPath("$[0].summary").value("Three days."))
                .andExpect(jsonPath("$[0].startDate").value("2099-07-10"))
                .andExpect(jsonPath("$[0].endDate").value("2099-07-12"))
                // "20:00", not Jackson's default "20:00:00"
                .andExpect(jsonPath("$[0].startTime").value("20:00"))
                .andExpect(jsonPath("$[0].endTime").value("13:00"))
                .andExpect(jsonPath("$[0].place.venue").value("Hotel Example"))
                .andExpect(jsonPath("$[0].place.city").value("Madrid"))
                .andExpect(jsonPath("$[0].place.country.code").value("ES"))
                .andExpect(jsonPath("$[0].place.church").value(nullValue()))
                .andExpect(jsonPath("$[0].registration").value("coming_soon"))
                .andExpect(jsonPath("$[0].cover").value(nullValue()))
                // The list never carries the page's text, nor anything internal
                .andExpect(jsonPath("$[0].description").doesNotExist())
                .andExpect(jsonPath("$[0].id").doesNotExist())
                .andExpect(jsonPath("$[0].published").doesNotExist());
    }

    @Test
    void anEventPageAddsItsDescription() throws Exception {
        mockMvc.perform(get("/api/events/conference"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Conference"))
                .andExpect(jsonPath("$.startTime").value("20:00"))
                .andExpect(jsonPath("$.place.city").value("Madrid"))
                .andExpect(jsonPath("$.description.length()").value(2))
                .andExpect(jsonPath("$.description[1]").value("Two."));
    }

    @Test
    void anUnknownEventIsA404WithItsCode() throws Exception {
        mockMvc.perform(get("/api/events/nowhere"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }
}
