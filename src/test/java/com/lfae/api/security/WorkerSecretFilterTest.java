package com.lfae.api.security;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorkerSecretFilterTest {
    private static final String SECRET = "a-test-secret-of-at-least-32-characters";

    @Test
    void withoutASecretEverythingPasses() throws Exception {
        MockHttpServletResponse response = run(new WorkerSecretFilter(""), getRequest("/api/languages"));

        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void aRequestWithoutTheHeaderIsRefused() throws Exception {
        MockHttpServletResponse response = run(new WorkerSecretFilter(SECRET), getRequest("/api/languages"));

        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void aWrongSecretIsRefused() throws Exception {
        MockHttpServletRequest request = getRequest("/api/languages");
        request.addHeader(WorkerSecretFilter.HEADER, SECRET + "x");

        assertThat(run(new WorkerSecretFilter(SECRET), request).getStatus()).isEqualTo(403);
    }

    @Test
    void theRightSecretPasses() throws Exception {
        MockHttpServletRequest request = getRequest("/api/languages");
        request.addHeader(WorkerSecretFilter.HEADER, SECRET);

        assertThat(run(new WorkerSecretFilter(SECRET), request).getStatus()).isEqualTo(200);
    }

    @Test
    void housekeepingPassesWithoutIt() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/internal/housekeeping");

        assertThat(run(new WorkerSecretFilter(SECRET), request).getStatus()).isEqualTo(200);
    }

    @Test
    void onlyThePostToHousekeepingIsLetThrough() throws Exception {
        MockHttpServletResponse response =
                run(new WorkerSecretFilter(SECRET), getRequest("/api/internal/housekeeping"));

        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void aShortSecretStopsTheStart() {
        assertThatThrownBy(() -> new WorkerSecretFilter("too-short"))
                .isInstanceOf(IllegalStateException.class);
    }

    private static MockHttpServletRequest getRequest(String uri) {
        return new MockHttpServletRequest("GET", uri);
    }

    /** Runs the filter; a request it lets through reaches the chain's end, which answers 200. */
    private static MockHttpServletResponse run(WorkerSecretFilter filter, MockHttpServletRequest request)
            throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    /** With the whole app: the filter must run before Spring Security, or a bot would get a 401. */
    @Nested
    @SpringBootTest(properties = "lfae.worker-secret=" + SECRET)
    @AutoConfigureMockMvc
    class InTheApp {

        @Autowired
        private MockMvc mockMvc;

        @Test
        void refusesBeforeSecurityAsks() throws Exception {
            mockMvc.perform(get("/api/me")).andExpect(status().isForbidden());
        }

        @Test
        void letsTheWorkerThrough() throws Exception {
            mockMvc.perform(get("/api/me").header(WorkerSecretFilter.HEADER, SECRET))
                    .andExpect(status().isUnauthorized());
        }
    }
}
