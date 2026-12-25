package com.lfae.api.controllers;

import com.lfae.api.models.entities.Role;
import com.lfae.api.support.WithLfaeUser;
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

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The dashboard's countries JSON; contributors read it too. The service tests cover names, counts and checks. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithLfaeUser(role = Role.CONTRIBUTOR)
class DashboardCountryControllerTest {

    @Autowired
    private MockMvc mockMvc;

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
    void listsEveryCountryWithItsNamesAndChurchCount() throws Exception {
        mockMvc.perform(get("/api/dashboard/countries").param("lang", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[0].code").value("FR"))
                .andExpect(jsonPath("$[0].name").value("France"))
                .andExpect(jsonPath("$[0].translations[0].languageCode").value("en"))
                .andExpect(jsonPath("$[0].translations[0].name").value("France"))
                .andExpect(jsonPath("$[0].churchCount").value(0));
    }

    @Test
    void readsOneCountry() throws Exception {
        mockMvc.perform(get("/api/dashboard/countries/pt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PT"))
                .andExpect(jsonPath("$.translations", hasSize(6)))
                .andExpect(jsonPath("$.usedBy", hasSize(0)));
    }

    @Test
    void listsTheCodesStillAvailable() throws Exception {
        mockMvc.perform(get("/api/dashboard/countries/available"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("AD"))
                .andExpect(jsonPath("$", hasSize(243)));
    }

    @Test
    @WithLfaeUser(role = Role.OWNER)
    void anOwnerAddsACountryWithALowercaseCode() throws Exception {
        String body = """
                { "code": " be ", "translations": [
                    { "languageCode": "en", "name": "  Belgium " },
                    { "languageCode": "es", "name": "" } ] }""";

        create(body)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/dashboard/countries/BE"))
                .andExpect(jsonPath("$.code").value("BE"))
                .andExpect(jsonPath("$.translations", hasSize(1)))
                .andExpect(jsonPath("$.translations[0].name").value("Belgium"))
                .andExpect(jsonPath("$.usedBy", hasSize(0)));
    }

    @Test
    @WithLfaeUser(role = Role.OWNER)
    void aMalformedCodeIsAValidationError() throws Exception {
        String body = """
                { "code": "BEL", "translations": [ { "languageCode": "en", "name": "Belgium" } ] }""";

        create(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.code").exists());
    }

    @Test
    @WithLfaeUser(role = Role.OWNER)
    void anOwnerRenamesACountry() throws Exception {
        String body = """
                { "translations": [ { "languageCode": "en", "name": "Portuguese Republic" } ] }""";

        write(put("/api/dashboard/countries/PT"), body)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PT"))
                .andExpect(jsonPath("$.translations", hasSize(1)))
                .andExpect(jsonPath("$.translations[0].name").value("Portuguese Republic"));
    }

    @Test
    @WithLfaeUser(role = Role.OWNER)
    void anOwnerDeletesACountryWithoutChurches() throws Exception {
        mockMvc.perform(delete("/api/dashboard/countries/IT").cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/dashboard/countries/IT")).andExpect(status().isNotFound());
    }

    @Test
    void anUnknownCountryIs404() throws Exception {
        mockMvc.perform(get("/api/dashboard/countries/BE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    private ResultActions create(String json) throws Exception {
        return write(post("/api/dashboard/countries"), json);
    }

    private ResultActions write(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mockMvc.perform(request
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}
