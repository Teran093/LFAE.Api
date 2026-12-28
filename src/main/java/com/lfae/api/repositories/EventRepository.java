package com.lfae.api.repositories;

import com.lfae.api.models.entities.Event;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Reads and writes events. */
public interface EventRepository extends JpaRepository<Event, UUID> {
    /** The dashboard's list: drafts and past events too, but not the trash. */
    @Query("SELECT e FROM Event e LEFT JOIN FETCH e.church WHERE e.deletedAt IS NULL")
    List<Event> findOutsideTrash();

    /** The dashboard's lookup: an event in the trash is not found (restore it first). */
    Optional<Event> findByIdAndDeletedAtIsNull(UUID id);

    /** The event to change it, its row locked until the transaction ends: see ChurchRepository. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Event> findWithLockByIdAndDeletedAtIsNull(UUID id);

    /** Whether the slug is taken, by an event in the trash too (the table's rule). */
    boolean existsBySlug(String slug);

    /** The event using the slug, in the trash or not: the dashboard says which when it's taken. */
    Optional<Event> findBySlug(String slug);

    /** The trash, for the owners' Trash tab. */
    List<Event> findByDeletedAtIsNotNull();

    /** The events trashed before cutoff, which the weekly housekeeping deletes for good. */
    List<Event> findByDeletedAtBefore(Instant cutoff);

    /** Every event at this church, the trash included. */
    List<Event> findByChurch_Id(UUID churchId);

    /** Whether the church has an event not over yet, a draft too: then it can't go to the trash. */
    @Query("""
            SELECT COUNT(e) > 0 FROM Event e
            WHERE e.church.id = :churchId AND e.deletedAt IS NULL AND COALESCE(e.endDate, e.startDate) >= :today""")
    boolean existsUpcomingAt(UUID churchId, LocalDate today);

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
