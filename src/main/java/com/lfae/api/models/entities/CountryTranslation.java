package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.util.UUID;

/** Name of a country in one language. */
@Entity
@Table(name = "country_translations")
public class CountryTranslation implements Translation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "country_code", nullable = false)
    private Country country;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "language_code", nullable = false)
    private Language language;

    @Column(name = "name", length = 100, nullable = false)
    private String name;

    protected CountryTranslation() {
    }

    public CountryTranslation(Country country, Language language, String name) {
        this.country = country;
        this.language = language;
        setName(name);
    }

    public UUID getId() {
        return id;
    }

    public Country getCountry() {
        return country;
    }

    public Language getLanguage() {
        return language;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name.trim();
    }
}
