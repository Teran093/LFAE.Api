package com.lfae.api.models.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "countries")
public class Country {
    /**
     * ISO 3166-1 alpha-2 code (uppercase) used as primary key.
     */
    @Id
    @Column(name = "code", length = 2, nullable = false, updatable = false)
    private String code;

    protected Country() {
    }

    public Country(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
