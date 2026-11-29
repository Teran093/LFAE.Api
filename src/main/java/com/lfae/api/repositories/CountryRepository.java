package com.lfae.api.repositories;

import com.lfae.api.models.dto.CountryDto;
import com.lfae.api.models.entities.Country;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CountryRepository extends JpaRepository<Country, String> {

    /** Every country, named in :displayCode (the code itself when there is no translation). */
    @Query("""
        select new com.lfae.api.models.dto.CountryDto(c.code, coalesce(t.name, c.code))
        from Country c
        left join CountryTranslation t
            on t.country = c and t.language.code = :displayCode
        order by coalesce(t.name, c.code)
        """)
    List<CountryDto> findAllByDisplayLanguage(@Param("displayCode") String displayCode);
}
