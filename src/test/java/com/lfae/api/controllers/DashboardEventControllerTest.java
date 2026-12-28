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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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

    @Test
    void theCoverReachesTheDashboardAndTheWebsite() throws Exception {
        String location = create();
        write(put(location + "/published"), "{\"published\": true}");

        String body = uploadCover(location, "{\"translations\": [{\"languageCode\": \"en\", \"altText\": \"People singing\"}]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.framing.focusX").value(50))
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(body, "$.url");
        String cover = location + "/cover/" + JsonPath.<String>read(body, "$.id");

        mockMvc.perform(get(URI.create(url).getPath())).andExpect(status().isOk()).andExpect(content().bytes(photo()));
        write(put(cover), """
                {"translations": [{"languageCode": "en", "altText": "A choir"}],
                 "framing": {"focusX": 80, "focusY": 20, "zoom": 1.5}}
                """).andExpect(status().isOk());
        mockMvc.perform(get(location))
                .andExpect(jsonPath("$.cover.url").value(url))
                .andExpect(jsonPath("$.cover.translations[0].altText").value("A choir"));
        mockMvc.perform(get("/api/events/conference").param("lang", "en"))
                .andExpect(jsonPath("$.cover.url").value(url))
                .andExpect(jsonPath("$.cover.alt").value("A choir"))
                .andExpect(jsonPath("$.cover.framing.zoom").value(1.5));

        write(delete(cover), "").andExpect(status().isNoContent());
        mockMvc.perform(get(location)).andExpect(jsonPath("$.cover").value(nullValue()));
    }

    @Test
    void aCoverWithWrongDataIsRefused() throws Exception {
        String location = create();

        uploadCover(location, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        uploadCover(location, "{\"translations\": [], \"framing\": {\"focusX\": 101, \"focusY\": 50, \"zoom\": 1}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void duplicatingAnswersWithTheNewDraft() throws Exception {
        String location = create();

        var response = write(post(location + "/duplicate"), "{\"startDate\": \"2100-07-09\", \"endDate\": \"2100-07-11\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("conference-2100"))
                .andExpect(jsonPath("$.published").value(false))
                .andReturn().getResponse();
        assertThat(response.getHeader("Location")).isNotEqualTo(location)
                .isEqualTo(EVENTS + "/" + JsonPath.read(response.getContentAsString(), "$.id"));

        write(post(location + "/duplicate"), "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.startDate").exists());
        write(post(location + "/duplicate"), "{\"startDate\": \"2100-07-09\", \"endDate\": \"2100-07-08\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @WithLfaeUser(role = Role.OWNER)
    void anEventGoesToTheTrashAndComesBack() throws Exception {
        String location = create();
        String id = location.substring(EVENTS.length() + 1);
        write(put(location + "/published"), "{\"published\": true}");

        write(delete(location), "").andExpect(status().isNoContent());
        mockMvc.perform(get("/api/events/conference")).andExpect(status().isNotFound());
        mockMvc.perform(get(location)).andExpect(status().isNotFound());
        mockMvc.perform(get(EVENTS + "/trash").param("lang", "es"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].title").value("Conference"))
                .andExpect(jsonPath("$[0].purgeAt").isString());

        write(post(EVENTS + "/trash/" + id + "/restore"), "").andExpect(status().isNoContent());
        mockMvc.perform(get("/api/events/conference")).andExpect(status().isOk());

        write(delete(EVENTS + "/trash/" + id), "").andExpect(status().isNotFound());
        write(delete(location), "").andExpect(status().isNoContent());
        write(delete(EVENTS + "/trash/" + id), "").andExpect(status().isNoContent());
        mockMvc.perform(get(EVENTS + "/trash")).andExpect(jsonPath("$.length()").value(0));
    }

    // As the dashboard sends it: the file, and the texts as a JSON part
    private ResultActions uploadCover(String location, String json) throws Exception {
        var request = multipart(location + "/cover")
                .file(new MockMultipartFile("file", "photo.webp", "image/webp", photo()))
                .file(new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8)));
        request.cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
        ResultActions result = mockMvc.perform(request);
        entityManager.flush();
        entityManager.clear();
        return result;
    }

    private static byte[] photo() throws IOException {
        try (InputStream in = DashboardEventControllerTest.class.getResourceAsStream("/images/lossy-40x30.webp")) {
            assertThat(in).isNotNull();
            return in.readAllBytes();
        }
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
