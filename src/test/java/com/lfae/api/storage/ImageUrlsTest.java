package com.lfae.api.storage;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ImageUrlsTest {

    @Test
    void joinsTheBaseUrlAndTheKeyWithOneSlash() {
        assertThat(new ImageUrls("https://images.example.com/").of("churches/a.webp"))
                .isEqualTo("https://images.example.com/churches/a.webp");
        assertThat(new ImageUrls("https://images.example.com").of("churches/a.webp"))
                .isEqualTo("https://images.example.com/churches/a.webp");
    }
}
