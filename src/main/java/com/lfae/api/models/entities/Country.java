package com.lfae.api.models.entities;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "countries")
public class Country {
    /**
     * ISO 3166-1 alpha-2 code (uppercase) used as primary key.
     */
    @Id
    @Column(name = "code", length = 2, nullable = false, updatable = false)
    private String code;

    /** Its name in each language; deleting the country deletes them. */
    @OneToMany(mappedBy = "country", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CountryTranslation> translations = new ArrayList<>();

    protected Country() {
    }

    public Country(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public List<CountryTranslation> getTranslations() {
        return translations;
    }
}
