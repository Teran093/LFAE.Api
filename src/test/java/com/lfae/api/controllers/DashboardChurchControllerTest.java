package com.lfae.api.controllers;

import com.jayway.jsonpath.JsonPath;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Managing churches through HTTP, signed in as an editor: status codes, JSON and who gets logged.
 * The service tests cover each rule; SecurityRulesTest covers the other roles.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithLfaeUser
class DashboardChurchControllerTest {

    private static final String CHURCHES = "/api/dashboard/churches";
    private static final String LISBON = """
            {
              "type": "church", "slug": "lisboa", "countryCode": "PT", "city": "Lisboa",
              "address": "Rua Example 1", "latitude": 38.722252, "longitude": -9.139337,
              "translations": [
                {"languageCode": "en", "name": "Church in Lisbon", "city": "Lisbon", "description": ""}
              ]
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private UserRepository userRepository;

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
    void creatingAnswersTheChurchAndShowsItOnTheWebsite() throws Exception {
        String body = write(post(CHURCHES), LISBON)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("church"))
                .andExpect(jsonPath("$.countryCode").value("PT"))
                .andExpect(jsonPath("$.translations[0].name").value("Church in Lisbon"))
                // An empty text is null, ready for the form
                .andExpect(jsonPath("$.translations[0].description").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        forget();

        mockMvc.perform(get(CHURCHES).param("lang", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].name").value("Church in Lisbon"))
                .andExpect(jsonPath("$[0].city").value("Lisboa"))
                .andExpect(jsonPath("$[0].localizedCity").value("Lisbon"))
                .andExpect(jsonPath("$[0].country.name").value("Portugal"));
        mockMvc.perform(get("/api/churches/lisboa")).andExpect(status().isOk());
        assertLastLine(ActivityAction.CREATE, id);
    }

    @Test
    void theLocationOfANewChurchOpensIt() throws Exception {
        String location = write(post(CHURCHES), LISBON)
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getHeader("Location");
        forget();

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("lisboa"));
    }

    @Test
    void theFormCanSendBackWhatItReceivedWithItsChanges() throws Exception {
        String id = createLisbon();
        String received = mockMvc.perform(get(CHURCHES + "/" + id)).andReturn().getResponse().getContentAsString();

        // The id and dates it also carries are ignored
        write(put(CHURCHES + "/" + id), received.replace("Rua Example 1", "Rua Example 2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.address").value("Rua Example 2"));
        forget();

        mockMvc.perform(get("/api/churches/lisboa")).andExpect(jsonPath("$.address").value("Rua Example 2"));
        assertLastLine(ActivityAction.UPDATE, id);
    }

    @Test
    void movingToTheTrashTakesItOffTheWebsite() throws Exception {
        String id = createLisbon();

        write(delete(CHURCHES + "/" + id), "").andExpect(status().isNoContent());
        forget();

        mockMvc.perform(get("/api/churches/lisboa")).andExpect(status().isNotFound());
        mockMvc.perform(get(CHURCHES + "/" + id)).andExpect(status().isNotFound());
        write(delete(CHURCHES + "/" + id), "")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        assertLastLine(ActivityAction.DELETE, id);
    }

    @Test
    void errorsCarryTheCodeTheDashboardReads() throws Exception {
        createLisbon();

        write(post(CHURCHES), LISBON)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CHURCH_SLUG_TAKEN"));
        write(post(CHURCHES), LISBON.replace("\"lisboa\"", "\"porto\"").replace("\"PT\"", "\"XX\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNKNOWN_COUNTRY"));
        write(post(CHURCHES), LISBON.replace("\"lisboa\"", "\"Not a slug\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.slug").exists());
        mockMvc.perform(get(CHURCHES + "/not-a-uuid")).andExpect(status().isBadRequest());
    }

    @Test
    void theSlugSuggestionReadsTheFormSoFar() throws Exception {
        createLisbon();

        mockMvc.perform(get(CHURCHES + "/slug-suggestion").param("city", "Lisboa").param("name", "Lisboa Centro"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("lisboa-centro"));
        // Nothing typed yet
        mockMvc.perform(get(CHURCHES + "/slug-suggestion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value(nullValue()));
    }

    private String createLisbon() throws Exception {
        String body = write(post(CHURCHES), LISBON)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        forget();
        return JsonPath.read(body, "$.id");
    }

    private ResultActions write(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mockMvc.perform(request
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private void assertLastLine(ActivityAction action, String churchId) {
        ActivityLog line = activityLogRepository.findAll().getLast();
        UUID editorId = userRepository.findAll().getFirst().getId();
        assertThat(line.getAction()).isEqualTo(action);
        assertThat(line.getTargetId()).isEqualTo(churchId);
        assertThat(line.getUserId()).isEqualTo(editorId);
    }

    // Writes everything and empties Hibernate's cache, so the next request reads from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
