package com.lfae.api.controllers;

import com.jayway.jsonpath.JsonPath;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.ConsentRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The churches' trash through HTTP, signed in as an owner: trash, list, restore and delete for good.
 * The service tests cover each rule; SecurityRulesTest covers the other roles.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithLfaeUser(role = Role.OWNER)
class ChurchTrashControllerTest {

    private static final String CHURCHES = "/api/dashboard/churches";
    private static final String TRASH = "/api/dashboard/churches/trash";
    private static final String LISBON = """
            {
              "type": "church", "slug": "lisboa", "countryCode": "PT", "city": "Lisboa",
              "translations": [{"languageCode": "en", "name": "Church in Lisbon"}],
              "contact": {
                "name": "Ana", "email": "ana@example.com",
                "newConsent": {"givenAt": "2026-12-01", "note": "Signed form"}
              },
              "meetings": []
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private ConsentRepository consentRepository;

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
    void aTrashedChurchIsListedAndCanBeRestored() throws Exception {
        String id = trashedLisbon();

        mockMvc.perform(get(TRASH).param("lang", "es"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].name").value("Church in Lisbon"))
                .andExpect(jsonPath("$[0].country.name").value("Portugal"))
                .andExpect(jsonPath("$[0].deletedByName").value("Test owner"))
                .andExpect(jsonPath("$[0].deletedAt").isString())
                .andExpect(jsonPath("$[0].purgeAt").isString());

        write(post(TRASH + "/" + id + "/restore")).andExpect(status().isNoContent());
        forget();

        mockMvc.perform(get("/api/churches/lisboa")).andExpect(status().isOk());
        mockMvc.perform(get(TRASH)).andExpect(jsonPath("$.length()").value(0));
        assertThat(actions()).containsExactly(ActivityAction.CREATE, ActivityAction.DELETE, ActivityAction.RESTORE);
    }

    @Test
    void deletingForGoodKeepsTheConsent() throws Exception {
        String id = trashedLisbon();

        write(delete(TRASH + "/" + id)).andExpect(status().isNoContent());
        forget();

        mockMvc.perform(get(TRASH)).andExpect(jsonPath("$.length()").value(0));
        assertThat(consentRepository.findAll()).singleElement()
                .satisfies(consent -> assertThat(consent.getChurchName()).isEqualTo("Church in Lisbon"));
        assertThat(actions()).containsExactly(ActivityAction.CREATE, ActivityAction.DELETE, ActivityAction.PURGE);
    }

    @Test
    void aChurchOutsideTheTrashIsNotFoundHere() throws Exception {
        String body = write(post(CHURCHES), LISBON).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        forget();

        write(post(TRASH + "/" + id + "/restore"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        write(delete(TRASH + "/" + id)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/churches/lisboa")).andExpect(status().isOk());
    }

    // Lisbon, created and moved to the trash through the API
    private String trashedLisbon() throws Exception {
        String body = write(post(CHURCHES), LISBON).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        forget();
        write(delete(CHURCHES + "/" + id)).andExpect(status().isNoContent());
        forget();
        return id;
    }

    private List<ActivityAction> actions() {
        return activityLogRepository.findAll().stream()
                .sorted((a, b) -> a.getId().compareTo(b.getId()))
                .map(ActivityLog::getAction)
                .toList();
    }

    private ResultActions write(MockHttpServletRequestBuilder request) throws Exception {
        return write(request, "");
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
