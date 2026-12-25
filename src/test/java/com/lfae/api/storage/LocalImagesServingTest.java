package com.lfae.api.storage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The local folder served at /images/ to visitors with no session, as R2 will serve it. */
@SpringBootTest
@AutoConfigureMockMvc
class LocalImagesServingTest {
    private static final byte[] CONTENT = {1, 2, 3};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ImageStorage storage;

    private final String key = "churches/" + UUID.randomUUID() + ".webp";

    @AfterEach
    void deleteFile() {
        storage.delete(key);
    }

    @Test
    void servesASavedPhotoToEveryone() throws Exception {
        storage.save(key, CONTENT, "image/webp");

        mockMvc.perform(get("/images/" + key))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/webp"))
                .andExpect(content().bytes(CONTENT))
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                // A file that isn't really WebP must never be run as something else
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void answers404ForAMissingPhoto() throws Exception {
        mockMvc.perform(get("/images/" + key)).andExpect(status().isNotFound());
    }
}
