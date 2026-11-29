package com.lfae.api.repositories;

import com.lfae.api.models.dto.TranslatedEventRow;
import com.lfae.api.models.entities.Event;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID> {

    /**
     * Active events with their texts in :lang, or in :defaultLang when there is no :lang translation.
     * Events with neither are left out. Texts never mix languages: name and description come from
     * the same translation.
     */
    String SELECT_TRANSLATED = """
            select new com.lfae.api.models.dto.TranslatedEventRow(
                e.id,
                case when tr.id is not null then tr.language.code else td.language.code end,
                case when tr.id is not null then tr.name else td.name end,
                case when tr.id is not null then tr.description else td.description end,
                c.code, coalesce(ct.name, c.code),
                e.city, e.address, e.startDate, e.endDate, e.timeZone)
            from Event e
            left join e.country c
            left join EventTranslation tr on tr.event = e and tr.language.code = :lang
            left join EventTranslation td on td.event = e and td.language.code = :defaultLang
            left join CountryTranslation ct on ct.country = c and ct.language.code = :lang
            where e.active = true
              and (tr.id is not null or td.id is not null)
            """;

    /** Events that haven't ended yet (or started, when they have no end date), soonest first. */
    @Query(SELECT_TRANSLATED + """
              and coalesce(e.endDate, e.startDate) >= :now
            order by e.startDate
            """)
    List<TranslatedEventRow> findUpcomingTranslated(
            @Param("lang") String lang,
            @Param("defaultLang") String defaultLang,
            @Param("now") Instant now);

    @Query(SELECT_TRANSLATED + """
              and e.id = :id
            """)
    Optional<TranslatedEventRow> findTranslatedById(
            @Param("id") UUID id,
            @Param("lang") String lang,
            @Param("defaultLang") String defaultLang);

    /** Every event (any status) with its translations in one query, for the dashboard list. */
    @EntityGraph(attributePaths = "translations")
    @Query("select e from Event e")
    List<Event> findAllWithTranslations(Sort sort);
}
