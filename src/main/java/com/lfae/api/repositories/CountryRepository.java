package com.lfae.api.repositories;

import com.lfae.api.models.entities.Country;
import org.springframework.data.jpa.repository.JpaRepository;

/** Reads the countries by their uppercase code ('PT'). */
public interface CountryRepository extends JpaRepository<Country, String> {
}
