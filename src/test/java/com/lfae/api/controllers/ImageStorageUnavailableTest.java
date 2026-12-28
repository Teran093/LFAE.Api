package com.lfae.api.controllers;

import com.jayway.jsonpath.JsonPath;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.Role;
import com.lfae.api.repositories.ChurchImageRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.support.TestImages;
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
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Production's image settings (lfae.images.storage=r2, serve-local=false) with R2 out of reach: an
 * upload is refused with a 503 and changes nothing, and the API serves no /images/ folder.
 */
@SpringBootTest(properties = {
        "lfae.images.storage=r2",
        "lfae.images.serve-local=false",
        // Nothing listens on port 1
        "lfae.images.r2.endpoint=http://127.0.0.1:1",
        "lfae.images.r2.bucket=photos",
        "lfae.images.r2.access-key-id=test-key",
        "lfae.images.r2.secret-access-key=test-secret"
})
@AutoConfigureMockMvc
@Transactional
@WithLfaeUser(role = Role.EDITOR)
class ImageStorageUnavailableTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private ChurchImageRepository churchImageRepository;

    @Autowired
    private JdbcClient jdbcClient;

    private Cookie xsrf;
    private String churchId;

    @BeforeEach
    void createLisbon() throws Exception {
        xsrf = mockMvc.perform(get("/api/languages")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        String body = mockMvc.perform(post("/api/dashboard/churches")
                        .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "church", "slug": "lisboa", "countryCode": "PT", "city": "Lisboa",
                                  "translations": [{"languageCode": "en", "name": "Church in Lisbon"}],
                                  "contact": null,
                                  "meetings": []
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        churchId = JsonPath.read(body, "$.id");
    }

    // Spring Session saves sessions in a transaction of its own, which the test's rollback doesn't undo
    @AfterTransaction
    void deleteSessions() {
        jdbcClient.sql("DELETE FROM spring_session").update();
    }

    @Test
    void anUploadIsRefusedAndTheOldCoverStays() throws Exception {
        Church church = entityManager.find(Church.class, UUID.fromString(churchId));
        Image oldCover = TestImages.cover(imageRepository, churchImageRepository, church,
                entityManager.find(Language.class, "en"), "The old cover", Instant.now());
        entityManager.flush();

        MockMultipartFile data = new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE,
                "{\"kind\": \"cover\", \"translations\": [{\"languageCode\": \"en\", \"altText\": \"A hall\"}]}"
                        .getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/dashboard/churches/" + churchId + "/images")
                        .file(new MockMultipartFile("file", "photo.webp", "image/webp", fixture()))
                        .file(data)
                        .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("IMAGE_STORAGE_UNAVAILABLE"));

        // The file is saved before any change, so the refusal left the old cover in place
        entityManager.clear();
        assertThat(churchImageRepository.findByChurch_Id(church.getId()))
                .singleElement()
                .satisfies(link -> assertThat(link.getImage().getId()).isEqualTo(oldCover.getId()));
        assertThat(imageRepository.count()).isEqualTo(1);
    }

    @Test
    void noImagesFolderIsServed() throws Exception {
        mockMvc.perform(get("/images/churches/" + UUID.randomUUID() + ".webp"))
                .andExpect(status().isNotFound());
    }

    private static byte[] fixture() throws IOException {
        try (InputStream in = ImageStorageUnavailableTest.class.getResourceAsStream("/images/lossy-40x30.webp")) {
            assertThat(in).isNotNull();
            return in.readAllBytes();
        }
    }
}
