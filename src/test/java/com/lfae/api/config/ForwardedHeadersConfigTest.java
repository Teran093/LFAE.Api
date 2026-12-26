package com.lfae.api.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** The address Google returns to: the website's, as the Worker says, never the API's own. */
@SpringBootTest
@AutoConfigureMockMvc
class ForwardedHeadersConfigTest {
    private static final String WEBSITE =
            "redirect_uri=https://lifeforall-europe.org/api/login/oauth2/code/google";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void googleReturnsToTheWebsite() throws Exception {
        assertThat(addressSentToGoogle(null)).contains(WEBSITE);
    }

    @Test
    void theHeaderCloudRunAddsDoesNotHideTheWebsite() throws Exception {
        assertThat(addressSentToGoogle("for=\"203.0.113.7\";proto=https")).contains(WEBSITE);
    }

    private String addressSentToGoogle(String forwarded) throws Exception {
        var request = get("/api/oauth2/authorization/google")
                .header("Host", "lfae-api.example.run.app")
                .header("X-Forwarded-Host", "lifeforall-europe.org")
                .header("X-Forwarded-Proto", "https");
        if (forwarded != null) {
            request.header("Forwarded", forwarded);
        }
        return mockMvc.perform(request).andReturn().getResponse().getHeader("Location");
    }
}
