package com.lfae.api.security;

import com.lfae.api.models.dto.UpdateUserRequest;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.services.UserService;
import com.lfae.api.support.TestUsers;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * What crosses Spring Session, with real rows in spring_session. Not @Transactional: the
 * AFTER_COMMIT listener and Spring Session only act after a commit, so each test commits and then
 * empties the tables it used.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SessionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FindByIndexNameSessionRepository<? extends Session> sessionRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private Clock clock;

    private User owner;
    private User editor;

    @BeforeEach
    void setUp() {
        emptyTables();
        owner = TestUsers.save(userRepository, clock, Role.OWNER);
        editor = TestUsers.save(userRepository, clock, Role.EDITOR);
    }

    @AfterEach
    void tearDown() {
        emptyTables();
    }

    @Test
    void aSavedSessionSignsIn() throws Exception {
        String session = signIn(editor);

        mockMvc.perform(get("/api/me").cookie(cookie(session))).andExpect(status().isOk());
    }

    @Test
    void deactivatingEndsEveryOneOfTheirSessions() throws Exception {
        String laptop = signIn(editor);
        signIn(editor);
        String ownerSession = signIn(owner);

        userService.update(owner.getId(), editor.getId(), new UpdateUserRequest(null, null, null, false));

        assertThat(sessionsOf(editor)).isZero();
        assertThat(sessionsOf(owner)).isEqualTo(1);
        mockMvc.perform(get("/api/me").cookie(cookie(laptop))).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me").cookie(cookie(ownerSession))).andExpect(status().isOk());
    }

    @Test
    void unlinkingGoogleEndsTheirSessions() {
        editor.setGoogleSubject("google-" + UUID.randomUUID());
        userRepository.saveAndFlush(editor);
        signIn(editor);
        signIn(editor);

        userService.unlinkGoogle(owner.getId(), editor.getId());

        assertThat(sessionsOf(editor)).isZero();
    }

    @Test
    void anOwnerCanEndSomeoneElsesSessions() {
        signIn(editor);
        signIn(owner);

        userService.revokeAllSessions(owner.getId(), editor.getId());

        assertThat(sessionsOf(editor)).isZero();
        assertThat(sessionsOf(owner)).isEqualTo(1);
    }

    @Test
    void signingOutEverywhereEndsTheirOwnSessions() throws Exception {
        String phone = signIn(editor);
        signIn(editor);

        Cookie xsrf = xsrfCookie();
        mockMvc.perform(post("/api/me/sessions/revoke").cookie(cookie(phone), xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent());

        assertThat(sessionsOf(editor)).isZero();
    }

    @Test
    void aRoleChangeKeepsTheSessionsAndAppliesAtOnce() throws Exception {
        String session = signIn(editor);
        mockMvc.perform(get("/api/dashboard/users").cookie(cookie(session))).andExpect(status().isForbidden());

        userService.update(owner.getId(), editor.getId(), new UpdateUserRequest(null, null, Role.OWNER, null));

        // The session still says editor; CurrentUserFilter uses the role in users
        assertThat(sessionsOf(editor)).isEqualTo(1);
        mockMvc.perform(get("/api/dashboard/users").cookie(cookie(session))).andExpect(status().isOk());
    }

    @Test
    void aUserDeactivatedOutsideTheApiIsSignedOutOnTheNextRequest() throws Exception {
        String session = signIn(editor);
        // As if changed in the database by hand: no event, so only CurrentUserFilter can notice
        jdbcClient.sql("UPDATE users SET active = false WHERE id = :id").param("id", editor.getId()).update();

        mockMvc.perform(get("/api/me").cookie(cookie(session))).andExpect(status().isUnauthorized());

        assertThat(sessionsOf(editor)).isZero();
    }

    @Test
    void aSessionOlderThan30DaysIsEnded() throws Exception {
        String session = signIn(editor);
        startedAgo(session, Duration.ofDays(30).plusMinutes(1));

        mockMvc.perform(get("/api/me").cookie(cookie(session))).andExpect(status().isUnauthorized());

        assertThat(sessionsOf(editor)).isZero();
    }

    @Test
    void aSessionJustUnder30DaysOldStillWorks() throws Exception {
        String session = signIn(editor);
        startedAgo(session, Duration.ofDays(30).minusMinutes(1));

        mockMvc.perform(get("/api/me").cookie(cookie(session))).andExpect(status().isOk());
    }

    @Test
    void visitorsCreateNoSessions() throws Exception {
        mockMvc.perform(get("/api/languages")).andExpect(status().isOk());
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/dashboard/users")).andExpect(status().isUnauthorized());
        Cookie xsrf = xsrfCookie();
        mockMvc.perform(post("/api/logout").cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())).andExpect(status().isNoContent());

        assertThat(jdbcClient.sql("SELECT count(*) FROM spring_session").query(Long.class).single()).isZero();
    }

    // Saves a session as a real Google sign-in leaves it, and returns its id
    private String signIn(User user) {
        return saveSession(sessionRepository, user);
    }

    private static <S extends Session> String saveSession(FindByIndexNameSessionRepository<S> repository, User user) {
        LfaeUser principal = new LfaeUser(user.getId(), user.getRole());
        S session = repository.createSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "google")));
        repository.save(session);
        return session.getId();
    }

    // CSRF as Angular does it: the XSRF-TOKEN cookie copied into a header. Spring Security's csrf()
    // post-processor would swap in a token store kept in the session, and create the sessions we count
    private Cookie xsrfCookie() throws Exception {
        return mockMvc.perform(get("/api/languages")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }

    // Spring Session's cookie holds the session id in Base64
    private static Cookie cookie(String sessionId) {
        return new Cookie("SESSION", Base64.getEncoder().encodeToString(sessionId.getBytes(StandardCharsets.UTF_8)));
    }

    private void startedAgo(String sessionId, Duration age) {
        jdbcClient.sql("UPDATE spring_session SET creation_time = :created WHERE session_id = :id")
                .param("created", clock.instant().minus(age).toEpochMilli())
                .param("id", sessionId)
                .update();
    }

    private int sessionsOf(User user) {
        return sessionRepository.findByPrincipalName(user.getId().toString()).size();
    }

    // These tests commit: refuse to empty anything but the tests' own database
    private void emptyTables() {
        String database = jdbcClient.sql("SELECT current_database()").query(String.class).single();
        assertThat(database).as("SessionIntegrationTest only runs on lfae_test").isEqualTo("lfae_test");
        jdbcClient.sql("DELETE FROM spring_session").update();
        jdbcClient.sql("DELETE FROM activity_log").update();
        jdbcClient.sql("DELETE FROM users").update();
    }
}
