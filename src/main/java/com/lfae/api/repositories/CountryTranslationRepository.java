package com.lfae.api.repositories;

import com.lfae.api.models.entities.CountryTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Reads the names of the countries. */
public interface CountryTranslationRepository extends JpaRepository<CountryTranslation, UUID> {
    /** Every country's name in these languages: a handful of rows, read once per request. */
    List<CountryTranslation> findByLanguage_CodeIn(Collection<String> languageCodes);
}
