package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.util.UUID;

/**
 * A church's texts in one language, all optional: the name and description fall back to English, the city
 * to the church's local name, so "Lisbon" is only written where it differs from "Lisboa".
 */
@Entity
@Table(name = "church_translations")
public class ChurchTranslation implements Translation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "church_id", nullable = false, updatable = false)
    private Church church;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "language_code", nullable = false, updatable = false)
    private Language language;

    @Column(name = "name", length = 150)
    private String name;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "description")
    private String description;

    protected ChurchTranslation() {
    }

    public ChurchTranslation(Church church, Language language, String name, String city, String description) {
        this.church = church;
        this.language = language;
        setTexts(name, city, description);
    }

    public UUID getId() {
        return id;
    }

    public Church getChurch() {
        return church;
    }

    public Language getLanguage() {
        return language;
    }

    public String getName() {
        return name;
    }

    public String getCity() {
        return city;
    }

    /** Paragraphs are separated by a blank line. */
    public String getDescription() {
        return description;
    }

    /** Blank texts become NULL. If all three end up empty, remove the translation from the church instead. */
    public void setTexts(String name, String city, String description) {
        this.name = blankToNull(name);
        this.city = blankToNull(city);
        this.description = blankToNull(description);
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
