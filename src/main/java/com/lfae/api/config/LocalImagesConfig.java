package com.lfae.api.config;

import com.lfae.api.storage.LocalImageStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

/**
 * Serves the local images folder at /images/, as R2 will at images.lifeforall-europe.org. Off in
 * production (lfae.images.serve-local=false), where the API never serves files.
 */
@Configuration
public class LocalImagesConfig implements WebMvcConfigurer {
    private final LocalImageStorage storage;
    private final boolean serveLocal;

    // Read at startup, not with @ConditionalOnProperty: the native image fixes conditions at build time
    public LocalImagesConfig(LocalImageStorage storage, @Value("${lfae.images.serve-local}") boolean serveLocal) {
        this.storage = storage;
        this.serveLocal = serveLocal;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        if (!serveLocal) {
            return;
        }
        // A file never changes (a new photo gets a new key), so browsers may keep it for a year
        registry.addResourceHandler("/images/**")
                .addResourceLocations(storage.rootLocation())
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }
}
