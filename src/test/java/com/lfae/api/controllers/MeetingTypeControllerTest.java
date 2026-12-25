package com.lfae.api.controllers;

import com.jayway.jsonpath.JsonPath;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The meeting types catalog and a church's meetings through HTTP, signed in as an owner. The service
 * tests cover each rule; SecurityRulesTest covers who may call what.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithLfaeUser(role = Role.OWNER)
class MeetingTypeControllerTest {

    private static final String TYPES = "/api/dashboard/meeting-types";
    private static final String YOUTH = """
            {"translations": [{"languageCode": "en", "name": "Youth meeting"}, {"languageCode": "es", "name": "Jóvenes"}]}
            """;
    private static final String YOUNG = """
            {"translations": [{"languageCode": "en", "name": "Young people"}]}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ActivityLogRepository activityLogRepository;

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
    void creatingAnswersTheTypeWithItsLocation() throws Exception {
        String location = write(post(TYPES), YOUTH)
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.translations[0].languageCode").value("en"))
                .andExpect(jsonPath("$.translations[0].name").value("Youth meeting"))
                .andExpect(jsonPath("$.usedBy.length()").value(0))
                .andReturn().getResponse().getHeader("Location");
        forget();

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.translations[1].name").value("Jóvenes"));
        mockMvc.perform(get(TYPES).param("lang", "es"))
                .andExpect(jsonPath("$[0].name").value("Jóvenes"))
                .andExpect(jsonPath("$[0].churchCount").value(0));
    }

    @Test
    void aChurchsMeetingsTravelInItsForm() throws Exception {
        String youth = createType(YOUTH);
        String church = """
                {
                  "type": "church", "slug": "lisboa", "countryCode": "PT", "city": "Lisboa",
                  "translations": [{"languageCode": "en", "name": "Church in Lisbon"}],
                  "meetings": [{"meetingTypeId": "%s", "weekday": "friday", "startTime": "20:00"}]
                }
                """.formatted(youth);

        String body = write(post("/api/dashboard/churches"), church)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.meetings[0].meetingTypeId").value(youth))
                .andExpect(jsonPath("$.meetings[0].weekday").value("friday"))
                .andExpect(jsonPath("$.meetings[0].startTime").value("20:00"))
                .andReturn().getResponse().getContentAsString();
        String churchId = JsonPath.read(body, "$.id");
        forget();

        // Sending back what it read changes nothing
        String received = mockMvc.perform(get("/api/dashboard/churches/" + churchId))
                .andReturn().getResponse().getContentAsString();
        write(put("/api/dashboard/churches/" + churchId), received).andExpect(status().isOk());
        forget();

        mockMvc.perform(get("/api/churches/lisboa")).andExpect(jsonPath("$.meetings[0].type").value("Youth meeting"));
        mockMvc.perform(get(TYPES + "/" + youth)).andExpect(jsonPath("$.usedBy[0].name").value("Church in Lisbon"));
        assertThat(actions()).containsExactly(ActivityAction.CREATE, ActivityAction.CREATE);
    }

    @Test
    void renamingReplacingAndDeletingAnswerAsTheDashboardExpects() throws Exception {
        String youth = createType(YOUTH);
        String young = createType(YOUNG);
        church(young);

        write(put(TYPES + "/" + youth), YOUTH.replace("Youth meeting", "Youth service"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.translations[0].name").value("Youth service"));
        write(delete(TYPES + "/" + young), "")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEETING_TYPE_IN_USE"));
        write(post(TYPES + "/" + young + "/replace"), "{\"replacementId\": \"" + youth + "\"}")
                .andExpect(status().isNoContent());
        forget();

        mockMvc.perform(get(TYPES + "/" + young)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/churches/lisboa")).andExpect(jsonPath("$.meetings[0].type").value("Youth service"));
        write(delete(TYPES + "/" + youth), "").andExpect(status().isConflict());
    }

    @Test
    void errorsCarryTheCodeTheDashboardReads() throws Exception {
        createType(YOUTH);

        write(post(TYPES), YOUTH.replace("Jóvenes", "Otros"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEETING_TYPE_NAME_TAKEN"));
        write(post(TYPES), "{\"translations\": [{\"languageCode\": \"es\", \"name\": \"Oración\"}]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEETING_TYPE_NAME_REQUIRED"));
        write(post(TYPES + "/" + UUID.randomUUID() + "/replace"), "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.replacementId").exists());
    }

    private String createType(String json) throws Exception {
        String body = write(post(TYPES), json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        forget();
        return JsonPath.read(body, "$.id");
    }

    // A church with one Friday meeting of this type, saved through the API
    private void church(String typeId) throws Exception {
        String church = """
                {
                  "type": "church", "slug": "lisboa", "countryCode": "PT", "city": "Lisboa",
                  "translations": [{"languageCode": "en", "name": "Church in Lisbon"}],
                  "meetings": [{"meetingTypeId": "%s", "weekday": "friday", "startTime": "20:00"}]
                }
                """.formatted(typeId);
        write(post("/api/dashboard/churches"), church).andExpect(status().isCreated());
        forget();
    }

    private List<ActivityAction> actions() {
        return activityLogRepository.findAll().stream().map(ActivityLog::getAction).toList();
    }

    private ResultActions write(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mockMvc.perform(request
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    // Writes everything and empties Hibernate's cache, so the next request reads from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
