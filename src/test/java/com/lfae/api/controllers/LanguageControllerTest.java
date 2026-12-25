package com.lfae.api.controllers;

import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.WithLfaeUser;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A language change through HTTP is logged with the owner who made it. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LanguageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcClient jdbcClient;

    // Spring Session saves sessions in a transaction of its own, which the test's rollback doesn't undo
    @AfterTransaction
    void deleteSessions() {
        jdbcClient.sql("DELETE FROM spring_session").update();
    }

    @Test
    @WithLfaeUser(role = Role.OWNER)
    void changingALanguageLogsWhoDidIt() throws Exception {
        // CSRF as Angular sends it, not spring-security-test's csrf() (see SessionIntegrationTest)
        Cookie xsrf = mockMvc.perform(get("/api/languages")).andReturn().getResponse().getCookie("XSRF-TOKEN");

        mockMvc.perform(put("/api/languages/fr")
                        .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\": true, \"isDefault\": false}"))
                .andExpect(status().isNoContent());

        User owner = userRepository.findByRoleAndActiveTrue(Role.OWNER).getFirst();
        assertThat(activityLogRepository.findAll()).singleElement().satisfies(line -> {
            assertThat(line.getAction()).isEqualTo(ActivityAction.ACTIVATE);
            assertThat(line.getUserId()).isEqualTo(owner.getId());
            assertThat(line.getTargetType()).isEqualTo("language");
            assertThat(line.getTargetId()).isEqualTo("fr");
            assertThat(line.getTargetName()).isEqualTo("French");
        });
    }
}
