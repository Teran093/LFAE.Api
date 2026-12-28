package com.lfae.api.repositories;

import com.lfae.api.models.entities.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Reads and writes events. */
public interface EventRepository extends JpaRepository<Event, UUID> {
    /** The website's list: published, not in the trash and not over on this day; the soonest first. */
    @Query("""
            SELECT e FROM Event e LEFT JOIN FETCH e.church
            WHERE e.published = TRUE AND e.deletedAt IS NULL AND COALESCE(e.endDate, e.startDate) >= :today
            ORDER BY e.startDate, e.startTime NULLS FIRST, e.slug""")
    List<Event> findUpcoming(LocalDate today);

    /** The website's page, with the same conditions as the list. */
    @Query("""
            SELECT e FROM Event e LEFT JOIN FETCH e.church
            WHERE e.slug = :slug
              AND e.published = TRUE AND e.deletedAt IS NULL AND COALESCE(e.endDate, e.startDate) >= :today""")
    Optional<Event> findUpcomingBySlug(String slug, LocalDate today);
}
