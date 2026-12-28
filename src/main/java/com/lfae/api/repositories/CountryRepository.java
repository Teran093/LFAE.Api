package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.Country;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/** Reads the countries by their uppercase code ('PT'), and tells which churches are in each. */
public interface CountryRepository extends JpaRepository<Country, String> {
    /** Every country with its names, in one query instead of one more per country. */
    @Query("select distinct c from Country c left join fetch c.translations")
    List<Country> findAllWithTranslations();

    /**
     * The church count of every country that has churches; one without churches isn't in the list.
     * Churches in the trash count too: they still keep the country from being deleted.
     */
    @Query("select new com.lfae.api.repositories.CountryUsage(c.country.code, count(c))"
            + " from Church c group by c.country.code")
    List<CountryUsage> countChurchesPerCountry();

    /** How many churches are in this country, those in the trash included: any keeps it from being deleted. */
    @Query("select count(c) from Church c where c.country.code = :code")
    long countChurchesIn(String code);

    /** How many events have their own place in this country, those in the trash included: they keep it too. */
    @Query("select count(e) from Event e where e.country.code = :code")
    long countEventsIn(String code);

    /** The churches in this country, those in the trash included, for the dashboard's form. */
    @Query("select c from Church c where c.country.code = :code")
    List<Church> findChurchesIn(String code);
}
