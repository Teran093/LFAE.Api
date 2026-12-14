package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.util.UUID;

/**
 * A church's texts in one language. Both are optional: the name falls back to English and the city
 * to the church's local name, so "Lisbon" is only written where it differs from "Lisboa".
 */
@Entity
@Table(name = "church_translations")
public class ChurchTranslation {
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

    protected ChurchTranslation() {
    }

    public ChurchTranslation(Church church, Language language, String name, String city) {
        this.church = church;
        this.language = language;
        setTexts(name, city);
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

    /** Blank texts become NULL. If both end up empty, remove the translation from the church instead. */
    public void setTexts(String name, String city) {
        this.name = blankToNull(name);
        this.city = blankToNull(city);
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
