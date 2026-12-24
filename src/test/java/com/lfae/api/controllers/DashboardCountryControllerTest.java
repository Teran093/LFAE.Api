package com.lfae.api.controllers;

import com.lfae.api.models.entities.Role;
import com.lfae.api.support.WithLfaeUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The dashboard's countries JSON; contributors read it too. The service test covers names and counts. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithLfaeUser(role = Role.CONTRIBUTOR)
class DashboardCountryControllerTest {

    @Autowired
    private MockMvc mockMvc;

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
    void anUnknownCountryIs404() throws Exception {
        mockMvc.perform(get("/api/dashboard/countries/BE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }
}
