package com.lfae.api.controllers;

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

/** The countries' JSON as the website receives it; the service test covers languages and order. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CountryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void listsEveryCountryWithCodeAndNameWithoutSigningIn() throws Exception {
        mockMvc.perform(get("/api/countries").param("lang", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[0].code").value("FR"))
                .andExpect(jsonPath("$[0].name").value("France"))
                .andExpect(jsonPath("$[0].length()").value(2));
    }
}
