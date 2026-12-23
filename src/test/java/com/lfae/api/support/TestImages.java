package com.lfae.api.support;

import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchImage;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.repositories.ChurchImageRepository;
import com.lfae.api.repositories.ImageRepository;

import java.time.Instant;
import java.util.UUID;

/** Puts a photo's rows on a church directly, for tests that read or delete photos but don't upload them. */
public final class TestImages {

    private TestImages() {
    }

    /** The church's cover, with an English alt text. No file is saved. */
    public static Image cover(ImageRepository images, ChurchImageRepository links, Church church, Language english,
                              String altText, Instant now) {
        Image image = image(images, english, altText, now);
        links.save(ChurchImage.cover(church, image));
        return image;
    }

    /** A gallery photo at that position, with an English alt text. No file is saved. */
    public static Image galleryPhoto(ImageRepository images, ChurchImageRepository links, Church church, Language english,
                                     String altText, int position, Instant now) {
        Image image = image(images, english, altText, now);
        links.save(ChurchImage.galleryPhoto(church, image, position));
        return image;
    }

    private static Image image(ImageRepository images, Language english, String altText, Instant now) {
        Image image = new Image("churches/" + UUID.randomUUID() + ".webp", Image.WEBP, 40, 30, 640, null, now);
        image.getTranslations().add(new ImageTranslation(image, english, altText, null));
        return images.save(image);
    }
}
