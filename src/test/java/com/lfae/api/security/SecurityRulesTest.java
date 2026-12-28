package com.lfae.api.security;

import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.time.Clock;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Who may call each endpoint, as one table. Adding an endpoint without adding it here fails
 * {@link #everyEndpointIsInTheTable()}; giving it the wrong rule fails {@link #appliesTheRule}.
 */
// csrf() replaces the app's cookie-based CSRF store with one kept in the session, for as long as the
// context lives: discard this context afterwards, so other tests see the real one
@DirtiesContext
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SecurityRulesTest {

    private static final String HOUSEKEEPING = "/api/internal/housekeeping";
    // Same value as src/test/resources/config/application.properties
    private static final String HOUSEKEEPING_TOKEN = "test-housekeeping-token-0123456789abcdef";

    /** Who the rule lets through. */
    enum Access { PUBLIC, SIGNED_IN, OWNER_OR_EDITOR, OWNER, NOBODY }

    /** Who makes the request: nobody signed in, or a user with that role. */
    enum Caller { ANONYMOUS, CONTRIBUTOR, EDITOR, OWNER }

    /** One row: an endpoint as the controller declares it, and who may call it. */
    record Endpoint(String method, String pattern, Access access) {

        // {id}, {imageId}, {code} and {slug} get values that exist nowhere: an allowed caller gets a 404 or 400,
        // which is fine, since only the 401 and 403 matter here
        String path() {
            return pattern.replace("{id}", UUID.randomUUID().toString())
                    .replace("{imageId}", UUID.randomUUID().toString())
                    .replace("{code}", "xx")
                    .replace("{slug}", "nowhere");
        }

        @Override
        public String toString() {
            return method + " " + pattern;
        }
    }

    private static final List<Endpoint> ENDPOINTS = List.of(
            new Endpoint("GET", "/api/languages", Access.PUBLIC),
            new Endpoint("PUT", "/api/languages/{code}", Access.OWNER),
            new Endpoint("GET", "/api/countries", Access.PUBLIC),
            new Endpoint("GET", "/api/dashboard/countries", Access.SIGNED_IN),
            new Endpoint("GET", "/api/dashboard/countries/{code}", Access.SIGNED_IN),
            new Endpoint("GET", "/api/dashboard/countries/available", Access.SIGNED_IN),
            new Endpoint("POST", "/api/dashboard/countries", Access.OWNER),
            new Endpoint("PUT", "/api/dashboard/countries/{code}", Access.OWNER),
            new Endpoint("DELETE", "/api/dashboard/countries/{code}", Access.OWNER),
            new Endpoint("GET", "/api/churches", Access.PUBLIC),
            new Endpoint("GET", "/api/churches/{slug}", Access.PUBLIC),
            new Endpoint("GET", "/api/events", Access.PUBLIC),
            new Endpoint("GET", "/api/events/{slug}", Access.PUBLIC),
            new Endpoint("GET", "/images/churches/{id}.webp", Access.PUBLIC),
            new Endpoint("GET", "/api/me", Access.SIGNED_IN),
            new Endpoint("POST", "/api/me/sessions/revoke", Access.SIGNED_IN),
            new Endpoint("GET", "/api/dashboard/users", Access.OWNER),
            new Endpoint("POST", "/api/dashboard/users", Access.OWNER),
            new Endpoint("GET", "/api/dashboard/users/{id}", Access.OWNER),
            new Endpoint("PATCH", "/api/dashboard/users/{id}", Access.OWNER),
            new Endpoint("POST", "/api/dashboard/users/{id}/sessions/revoke", Access.OWNER),
            new Endpoint("POST", "/api/dashboard/users/{id}/google/unlink", Access.OWNER),
            new Endpoint("GET", "/api/dashboard/events", Access.SIGNED_IN),
            new Endpoint("GET", "/api/dashboard/events/{id}", Access.SIGNED_IN),
            new Endpoint("GET", "/api/dashboard/events/slug-suggestion", Access.SIGNED_IN),
            new Endpoint("POST", "/api/dashboard/events", Access.SIGNED_IN),
            new Endpoint("PUT", "/api/dashboard/events/{id}", Access.SIGNED_IN),
            new Endpoint("PUT", "/api/dashboard/events/{id}/published", Access.SIGNED_IN),
            new Endpoint("POST", "/api/dashboard/events/{id}/duplicate", Access.SIGNED_IN),
            new Endpoint("POST", "/api/dashboard/events/{id}/cover", Access.SIGNED_IN),
            new Endpoint("PUT", "/api/dashboard/events/{id}/cover/{imageId}", Access.SIGNED_IN),
            new Endpoint("DELETE", "/api/dashboard/events/{id}/cover/{imageId}", Access.SIGNED_IN),
            new Endpoint("DELETE", "/api/dashboard/events/{id}", Access.OWNER_OR_EDITOR),
            new Endpoint("GET", "/api/dashboard/events/trash", Access.OWNER),
            new Endpoint("POST", "/api/dashboard/events/trash/{id}/restore", Access.OWNER),
            new Endpoint("DELETE", "/api/dashboard/events/trash/{id}", Access.OWNER),
            new Endpoint("GET", "/api/dashboard/churches", Access.SIGNED_IN),
            new Endpoint("GET", "/api/dashboard/churches/{id}", Access.SIGNED_IN),
            new Endpoint("GET", "/api/dashboard/churches/slug-suggestion", Access.OWNER_OR_EDITOR),
            new Endpoint("POST", "/api/dashboard/churches", Access.OWNER_OR_EDITOR),
            new Endpoint("PUT", "/api/dashboard/churches/{id}", Access.OWNER_OR_EDITOR),
            new Endpoint("DELETE", "/api/dashboard/churches/{id}", Access.OWNER_OR_EDITOR),
            new Endpoint("POST", "/api/dashboard/churches/{id}/images", Access.OWNER_OR_EDITOR),
            new Endpoint("PUT", "/api/dashboard/churches/{id}/images/{imageId}", Access.OWNER_OR_EDITOR),
            new Endpoint("PUT", "/api/dashboard/churches/{id}/gallery", Access.OWNER_OR_EDITOR),
            new Endpoint("DELETE", "/api/dashboard/churches/{id}/images/{imageId}", Access.OWNER_OR_EDITOR),
            new Endpoint("GET", "/api/dashboard/churches/trash", Access.OWNER),
            new Endpoint("POST", "/api/dashboard/churches/trash/{id}/restore", Access.OWNER),
            new Endpoint("DELETE", "/api/dashboard/churches/trash/{id}", Access.OWNER),
            new Endpoint("GET", "/api/dashboard/meeting-types", Access.SIGNED_IN),
            new Endpoint("GET", "/api/dashboard/meeting-types/{id}", Access.SIGNED_IN),
            new Endpoint("POST", "/api/dashboard/meeting-types", Access.OWNER_OR_EDITOR),
            new Endpoint("PUT", "/api/dashboard/meeting-types/{id}", Access.OWNER),
            new Endpoint("POST", "/api/dashboard/meeting-types/{id}/replace", Access.OWNER),
            new Endpoint("DELETE", "/api/dashboard/meeting-types/{id}", Access.OWNER),
            new Endpoint("GET", "/api/dashboard/activity", Access.OWNER),
            // Open to all, but it checks its own token: tested on its own below
            new Endpoint("POST", HOUSEKEEPING, Access.PUBLIC),
            // No rule: the final denyAll() refuses them, even to owners
            new Endpoint("DELETE", "/api/dashboard/users/{id}", Access.NOBODY),
            new Endpoint("GET", HOUSEKEEPING, Access.NOBODY),
            // The public churches routes are read-only: the dashboard writes through its own routes
            new Endpoint("POST", "/api/churches", Access.NOBODY),
            new Endpoint("PUT", "/api/churches/{slug}", Access.NOBODY),
            new Endpoint("DELETE", "/api/churches/{slug}", Access.NOBODY),
            new Endpoint("POST", "/api/events", Access.NOBODY),
            new Endpoint("PUT", "/api/events/{slug}", Access.NOBODY),
            new Endpoint("DELETE", "/api/events/{slug}", Access.NOBODY),
            new Endpoint("POST", "/api/countries", Access.NOBODY),
            new Endpoint("GET", "/api/dashboard/unknown", Access.NOBODY),
            new Endpoint("GET", "/api/unknown", Access.NOBODY)
    );

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private Clock clock;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    // One saved user per role, rolled back after each test
    private final Map<Role, LfaeUser> users = new EnumMap<>(Role.class);

    @BeforeEach
    void createUsers() {
        for (Role role : Role.values()) {
            users.put(role, new LfaeUser(TestUsers.save(userRepository, clock, role).getId(), role));
        }
    }

    static Stream<Arguments> endpointsAndCallers() {
        return ENDPOINTS.stream()
                .filter(endpoint -> !endpoint.pattern().equals(HOUSEKEEPING) || endpoint.access() == Access.NOBODY)
                .flatMap(endpoint -> Arrays.stream(Caller.values()).map(caller -> Arguments.of(endpoint, caller)));
    }

    @ParameterizedTest(name = "{0} as {1}")
    @MethodSource("endpointsAndCallers")
    void appliesTheRule(Endpoint endpoint, Caller caller) throws Exception {
        MockHttpServletRequestBuilder request = request(HttpMethod.valueOf(endpoint.method()), endpoint.path())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .with(csrf());
        if (caller != Caller.ANONYMOUS) {
            request.with(authentication(tokenFor(Role.valueOf(caller.name()))));
        }

        var result = mockMvc.perform(request);

        if (isAllowed(endpoint.access(), caller)) {
            int status = result.andReturn().getResponse().getStatus();
            assertThat(status).as("%s as %s", endpoint, caller).isNotIn(401, 403).isLessThan(500);
        } else if (caller == Caller.ANONYMOUS) {
            result.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        } else {
            result.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        }
    }

    // Spring Session saves sessions in a transaction of its own, which the test's rollback doesn't undo
    @AfterTransaction
    void deleteSessions() {
        jdbcClient.sql("DELETE FROM spring_session").update();
    }

    @Test
    void everyEndpointIsInTheTable() {
        Set<String> declared = handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getMethodsCondition().getMethods().stream()
                        .flatMap(method -> info.getPathPatternsCondition().getPatternValues().stream()
                                .map(pattern -> method.name() + " " + pattern)))
                // Spring Boot's own /error isn't ours
                .filter(endpoint -> endpoint.contains(" /api/"))
                .collect(Collectors.toSet());
        Set<String> inTable = ENDPOINTS.stream()
                .filter(endpoint -> endpoint.access() != Access.NOBODY)
                // /images/ is a folder of files (LocalImagesConfig), not a controller
                .filter(endpoint -> endpoint.pattern().startsWith("/api/"))
                .map(Endpoint::toString)
                .collect(Collectors.toSet());

        assertThat(inTable).as("add new endpoints to ENDPOINTS").isEqualTo(declared);
    }

    @Test
    void writeWithoutCsrfTokenIsRefused() throws Exception {
        mockMvc.perform(patch("/api/dashboard/users/" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content("{}")
                        .with(authentication(tokenFor(Role.OWNER))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
    }

    @Test
    void writeWithWrongCsrfTokenIsRefused() throws Exception {
        mockMvc.perform(patch("/api/dashboard/users/" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content("{}")
                        .with(authentication(tokenFor(Role.OWNER)))
                        .with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
    }

    @Test
    void logoutWorksSignedInOrNot() throws Exception {
        mockMvc.perform(post("/api/logout").with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/logout").with(csrf()).with(authentication(tokenFor(Role.EDITOR))))
                .andExpect(status().isNoContent());
    }

    @Test
    void logoutNeedsCsrfToken() throws Exception {
        mockMvc.perform(post("/api/logout").with(authentication(tokenFor(Role.EDITOR))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
    }

    @Test
    void housekeepingWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(post(HOUSEKEEPING))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void housekeepingWithWrongTokenIsUnauthorized() throws Exception {
        mockMvc.perform(post(HOUSEKEEPING).header("Authorization", "Bearer " + HOUSEKEEPING_TOKEN + "x"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(HOUSEKEEPING).header("Authorization", HOUSEKEEPING_TOKEN))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void housekeepingIgnoresTheSession() throws Exception {
        // An owner's session is no substitute for the token
        mockMvc.perform(post(HOUSEKEEPING).with(csrf()).with(authentication(tokenFor(Role.OWNER))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void housekeepingWithTokenNeedsNoCsrf() throws Exception {
        mockMvc.perform(post(HOUSEKEEPING).header("Authorization", "Bearer " + HOUSEKEEPING_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activityLinesDeleted").isNumber())
                .andExpect(jsonPath("$.sessionsDeleted").isNumber());
    }

    @Test
    void googleSignInStartsForAnyone() throws Exception {
        mockMvc.perform(get("/api/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection());
    }

    private OAuth2AuthenticationToken tokenFor(Role role) {
        LfaeUser user = users.get(role);
        return new OAuth2AuthenticationToken(user, user.getAuthorities(), "google");
    }

    private static boolean isAllowed(Access access, Caller caller) {
        return switch (access) {
            case PUBLIC -> true;
            case SIGNED_IN -> caller != Caller.ANONYMOUS;
            case OWNER_OR_EDITOR -> caller == Caller.OWNER || caller == Caller.EDITOR;
            case OWNER -> caller == Caller.OWNER;
            case NOBODY -> false;
        };
    }
}
