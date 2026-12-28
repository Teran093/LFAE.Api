package com.lfae.api.support;

import com.lfae.api.services.ChurchImageService;
import com.lfae.api.services.EventImageService;
import com.lfae.api.services.ImageService;
import com.lfae.api.storage.ImageFiles;
import com.lfae.api.storage.ImageUrls;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * The photo services and what it need, for @DataJpaTest classes whose services show or delete photos.
 * Files go to an InMemoryImageStorage, which a test can autowire to see them.
 */
@TestConfiguration
@Import({ChurchImageService.class, EventImageService.class, ImageService.class, ImageFiles.class, ImageUrls.class})
public class ImageTestBeans {
    @Bean
    InMemoryImageStorage imageStorage() {
        return new InMemoryImageStorage();
    }
}
