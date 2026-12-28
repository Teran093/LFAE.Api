package com.lfae.api.controllers;

import com.jayway.jsonpath.JsonPath;
import com.lfae.api.models.entities.Role;
import com.lfae.api.support.WithLfaeUser;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Managing events through HTTP, signed in as a contributor, who can do all of this. The service test
 * covers each rule; SecurityRulesTest covers who may call what.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithLfaeUser(role = Role.CONTRIBUTOR)
class DashboardEventControllerTest {

    private static final String EVENTS = "/api/dashboard/events";
    // Far away: these tests run with the real clock
    private static final String CONFERENCE = """
            {
              "slug": "conference", "startDate": "2099-07-10", "endDate": "2099-07-12", "startTime": "20:00", "endTime": null,
              "churchId": null, "place": {"venue": "Hotel Example", "city": "Madrid", "countryCode": "ES"},
              "registration": "coming_soon", "registrationUrl": null,
              "translations": [{"languageCode": "en", "title": "Conference"}], "version": 1
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcClient jdbcClient;

    private Cookie xsrf;

    // CSRF as Angular sends it, not spring-security-test's csrf() (see SessionIntegrationTest)
    @BeforeEach
    void readCsrfCookie() throws Exception {
        xsrf = mockMvc.perform(get("/api/languages")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }

    // Spring Session saves sessions in a transaction of its own, which the test's rollback doesn't undo
    @AfterTransaction
    void deleteSessions() {
        jdbcClient.sql("DELETE FROM spring_session").update();
    }

    @Test
    void aNewEventIsOnTheWebsiteOnlyWhileItIsPublished() throws Exception {
        String location = create();

        mockMvc.perform(get("/api/events/conference")).andExpect(status().isNotFound());

        write(put(location + "/published"), "{\"published\": true}").andExpect(status().isNoContent());
        mockMvc.perform(get("/api/events/conference")).andExpect(status().isOk());

        write(put(location + "/published"), "{\"published\": false}").andExpect(status().isNoContent());
        mockMvc.perform(get("/api/events/conference")).andExpect(status().isNotFound());
    }

    @Test
    void theAnswerCanBeSentBackAsTheForm() throws Exception {
        String location = create();

        String saved = mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startTime").value("20:00"))
                .andExpect(jsonPath("$.endTime").value(nullValue()))
                .andExpect(jsonPath("$.registration").value("coming_soon"))
                .andExpect(jsonPath("$.place.city").value("Madrid"))
                .andExpect(jsonPath("$.churchId").value(nullValue()))
                .andReturn().getResponse().getContentAsString();

        write(put(location), saved)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        write(put(location), saved.replace("Conference", "Renamed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.translations[0].title").value("Renamed"))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void theListAndTheSlugSuggestion() throws Exception {
        create();

        mockMvc.perform(get(EVENTS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Conference"))
                .andExpect(jsonPath("$[0].published").value(false))
                .andExpect(jsonPath("$[0].over").value(false))
                .andExpect(jsonPath("$[0].country.name").value("Spain"));
        // Not read as an event's id
        mockMvc.perform(get(EVENTS + "/slug-suggestion").param("title", "Conference").param("year", "2100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("conference-2100"));
    }

    @Test
    void wrongDataSaysWhichField() throws Exception {
        write(post(EVENTS), CONFERENCE.replace("\"Madrid\"", "\"\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors['place.city']").exists());
        String location = create();
        write(put(location + "/published"), "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.published").exists());
    }

    /** Creates the conference and answers its address. */
    private String create() throws Exception {
        var response = write(post(EVENTS), CONFERENCE)
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.published").value(false))
                .andReturn().getResponse();
        entityManager.flush();
        entityManager.clear();
        String id = JsonPath.read(response.getContentAsString(), "$.id");
        assertThat(response.getHeader("Location")).isEqualTo(EVENTS + "/" + id);
        return response.getHeader("Location");
    }

    // Written and forgotten, so the next request reads from the tables
    private ResultActions write(MockHttpServletRequestBuilder request, String json) throws Exception {
        ResultActions result = mockMvc.perform(request
                .cookie(xsrf)
                .header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
        entityManager.flush();
        entityManager.clear();
        return result;
    }
}
