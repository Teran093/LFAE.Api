package com.lfae.api.support;

import com.lfae.api.models.entities.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Checks the test setup itself: @WithLfaeUser signs in through the real filters. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WithLfaeUserTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    // Spring Session saves sessions in a transaction of its own, which the test's rollback doesn't undo
    @AfterTransaction
    void deleteSessions() {
        jdbcClient.sql("DELETE FROM spring_session").update();
    }

    @Test
    void withoutUserIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @WithLfaeUser
    void defaultsToEditor() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("editor"))
                .andExpect(jsonPath("$.displayName").value("Test editor"));
    }

    @Test
    @WithLfaeUser(role = Role.OWNER)
    void signsInWithTheGivenRole() throws Exception {
        mockMvc.perform(get("/api/dashboard/users"))
                .andExpect(status().isOk());
    }

    @Test
    @WithLfaeUser(role = Role.CONTRIBUTOR)
    void currentUserFilterSeesTheUser() throws Exception {
        // An owner-only route: 403 (signed in, wrong role), not 401, so the filter found the row
        mockMvc.perform(get("/api/dashboard/users"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
}
