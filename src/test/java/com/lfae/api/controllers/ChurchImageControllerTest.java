package com.lfae.api.controllers;

import com.jayway.jsonpath.JsonPath;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ActivityLogRepository;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A church's photos through HTTP, signed in as an editor: a multipart upload as the dashboard will
 * send it, then texts, order and deletion. The files go to the local folder and are served at
 * /images/; the test's rollback deletes them again (ImageFiles). The service tests cover each rule,
 * SecurityRulesTest the other roles, ChurchImageServerTest what needs a real server.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithLfaeUser(role = Role.EDITOR)
class ChurchImageControllerTest {

    private static final String CHURCHES = "/api/dashboard/churches";
    private static final String LISBON = """
            {
              "type": "church", "slug": "lisboa", "countryCode": "PT", "city": "Lisboa",
              "translations": [{"languageCode": "en", "name": "Church in Lisbon"}],
              "contact": null,
              "meetings": []
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcClient jdbcClient;

    private Cookie xsrf;
    private String churchId;

    // CSRF as Angular sends it, not spring-security-test's csrf() (see SessionIntegrationTest)
    @BeforeEach
    void createLisbon() throws Exception {
        xsrf = mockMvc.perform(get("/api/languages")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        String body = write(post(CHURCHES), LISBON).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        churchId = JsonPath.read(body, "$.id");
        forget();
    }

    // Spring Session saves sessions in a transaction of its own, which the test's rollback doesn't undo
    @AfterTransaction
    void deleteSessions() {
        jdbcClient.sql("DELETE FROM spring_session").update();
    }

    @Test
    void anUploadedPhotoReachesTheDashboardAndTheWebsite() throws Exception {
        byte[] file = fixture("lossy-40x30.webp");

        String body = upload(file, """
                {"kind": "gallery", "translations": [
                  {"languageCode": "en", "altText": "Young people reading together", "caption": "Youth meeting"},
                  {"languageCode": "pt", "altText": "Jovens a ler juntos"}
                ]}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.width").value(40))
                .andExpect(jsonPath("$.height").value(30))
                .andExpect(jsonPath("$.translations[0].languageCode").value("en"))
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(body, "$.url");
        forget();

        // The file is served at its URL, byte for byte
        mockMvc.perform(get(URI.create(url).getPath()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/webp"))
                .andExpect(content().bytes(file));
        mockMvc.perform(get(CHURCHES + "/" + churchId))
                .andExpect(jsonPath("$.cover").doesNotExist())
                .andExpect(jsonPath("$.gallery.length()").value(1))
                .andExpect(jsonPath("$.gallery[0].url").value(url));
        // The website gets one text per photo (only English is active in lfae_test)
        mockMvc.perform(get("/api/churches/lisboa").param("lang", "en"))
                .andExpect(jsonPath("$.gallery[0].alt").value("Young people reading together"))
                .andExpect(jsonPath("$.gallery[0].caption").value("Youth meeting"));
        assertThat(actions()).containsExactly(ActivityAction.CREATE, ActivityAction.UPDATE);
    }

    @Test
    void textsOrderAndDeletion() throws Exception {
        String first = uploadGalleryPhoto("A park");
        String second = uploadGalleryPhoto("A hall");
        forget();

        write(put(CHURCHES + "/" + churchId + "/images/" + first),
                "{\"translations\": [{\"languageCode\": \"en\", \"altText\": \"A park in spring\"}]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.translations[0].altText").value("A park in spring"));
        write(put(CHURCHES + "/" + churchId + "/gallery"),
                "{\"imageIds\": [\"" + second + "\", \"" + first + "\"]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(second));
        write(put(CHURCHES + "/" + churchId + "/gallery"), "{\"imageIds\": [\"" + first + "\"]}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GALLERY_CHANGED"));
        write(delete(CHURCHES + "/" + churchId + "/images/" + second)).andExpect(status().isNoContent());
        forget();

        mockMvc.perform(get(CHURCHES + "/" + churchId))
                .andExpect(jsonPath("$.gallery.length()").value(1))
                .andExpect(jsonPath("$.gallery[0].id").value(first))
                .andExpect(jsonPath("$.gallery[0].translations[0].altText").value("A park in spring"));
        // Create, two uploads, texts, order, deletion: the refused order logs nothing
        assertThat(actions()).containsExactly(ActivityAction.CREATE, ActivityAction.UPDATE, ActivityAction.UPDATE,
                ActivityAction.UPDATE, ActivityAction.UPDATE, ActivityAction.UPDATE);
    }

    @Test
    void theCoversFramingReachesTheDashboardAndTheWebsite() throws Exception {
        String body = upload(fixture("lossy-40x30.webp"), """
                {"kind": "cover", "translations": [{"languageCode": "en", "altText": "The door"}],
                 "framing": {"focusX": 30.5, "focusY": 12, "zoom": 1.25}}
                """)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String cover = CHURCHES + "/" + churchId + "/images/" + JsonPath.<String>read(body, "$.id");
        forget();

        mockMvc.perform(get(CHURCHES + "/" + churchId))
                .andExpect(jsonPath("$.cover.framing.focusX").value(30.5))
                .andExpect(jsonPath("$.cover.framing.zoom").value(1.25));

        write(put(cover), """
                {"translations": [{"languageCode": "en", "altText": "The door"}],
                 "framing": {"focusX": 80, "focusY": 20, "zoom": 1}}
                """).andExpect(status().isOk());
        forget();
        // The list and the church's page both frame it
        mockMvc.perform(get("/api/churches").param("lang", "en"))
                .andExpect(jsonPath("$[0].cover.framing.focusX").value(80.0));
        mockMvc.perform(get("/api/churches/lisboa").param("lang", "en"))
                .andExpect(jsonPath("$.cover.framing.focusX").value(80.0))
                .andExpect(jsonPath("$.cover.framing.focusY").value(20.0))
                .andExpect(jsonPath("$.cover.framing.zoom").value(1.0));
    }

    @Test
    void aFramingOutOfRangeIsRefused() throws Exception {
        for (String framing : List.of(
                "{\"focusX\": -1, \"focusY\": 50, \"zoom\": 1}",
                "{\"focusX\": 50, \"focusY\": 101, \"zoom\": 1}",
                "{\"focusX\": 50, \"focusY\": 50, \"zoom\": 0.9}",
                "{\"focusX\": 50, \"focusY\": 50, \"zoom\": 2.1}",
                "{\"focusX\": 50, \"focusY\": 50}")) {
            upload(fixture("lossy-40x30.webp"), "{\"kind\": \"cover\", \"translations\": ["
                    + "{\"languageCode\": \"en\", \"altText\": \"The door\"}], \"framing\": " + framing + "}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
    }

    @Test
    void refusedUploadsAnswerWithTheirCode() throws Exception {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes(StandardCharsets.UTF_8);
        String alt = "{\"kind\": \"gallery\", \"translations\": [{\"languageCode\": \"en\", \"altText\": \"A park\"}]}";

        upload(svg, alt)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMAGE_NOT_WEBP"));
        upload(fixture("lossy-40x30.webp"), "{\"kind\": \"gallery\", \"translations\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMAGE_ALT_REQUIRED"));
        // @Valid on the JSON part, as on any request body
        upload(fixture("lossy-40x30.webp"), "{\"translations\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        // No file part at all
        mockMvc.perform(withCsrf(multipart(CHURCHES + "/" + churchId + "/images")
                        .file(new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE, alt.getBytes(StandardCharsets.UTF_8)))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(CHURCHES + "/" + churchId)).andExpect(jsonPath("$.gallery.length()").value(0));
        assertThat(actions()).containsExactly(ActivityAction.CREATE);
    }

    private String uploadGalleryPhoto(String englishAltText) throws Exception {
        String body = upload(fixture("lossy-40x30.webp"), "{\"kind\": \"gallery\", \"translations\": ["
                + "{\"languageCode\": \"en\", \"altText\": \"" + englishAltText + "\"}]}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    // As the dashboard sends it: the file, and the texts as a JSON part
    private ResultActions upload(byte[] file, String json) throws Exception {
        return mockMvc.perform(withCsrf(multipart(CHURCHES + "/" + churchId + "/images")
                .file(new MockMultipartFile("file", "photo.webp", "image/webp", file))
                .file(new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8)))));
    }

    private MockMultipartHttpServletRequestBuilder withCsrf(MockMultipartHttpServletRequestBuilder request) {
        request.cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
        return request;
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

    private static byte[] fixture(String name) throws IOException {
        try (InputStream in = ChurchImageControllerTest.class.getResourceAsStream("/images/" + name)) {
            assertThat(in).as(name).isNotNull();
            return in.readAllBytes();
        }
    }

    // Writes everything and empties Hibernate's cache, so the next request reads from the tables
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}
