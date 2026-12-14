package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.util.UUID;

/** An image's alt text and caption in one language. Both optional; the English alt text is required by the API. */
@Entity
@Table(name = "image_translations")
public class ImageTranslation implements Translation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "image_id", nullable = false, updatable = false)
    private Image image;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "language_code", nullable = false, updatable = false)
    private Language language;

    @Column(name = "alt_text", length = 250)
    private String altText;

    @Column(name = "caption", length = 150)
    private String caption;

    protected ImageTranslation() {
    }

    public ImageTranslation(Image image, Language language, String altText, String caption) {
        this.image = image;
        this.language = language;
        setTexts(altText, caption);
    }

    public UUID getId() {
        return id;
    }

    public Image getImage() {
        return image;
    }

    public Language getLanguage() {
        return language;
    }

    public String getAltText() {
        return altText;
    }

    public String getCaption() {
        return caption;
    }

    /** Blank texts become NULL. If both end up empty, remove the translation from the image instead. */
    public void setTexts(String altText, String caption) {
        this.altText = blankToNull(altText);
        this.caption = blankToNull(caption);
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed;
    }
}
