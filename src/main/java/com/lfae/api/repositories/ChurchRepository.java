package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Reads and writes churches. */
public interface ChurchRepository extends JpaRepository<Church, UUID> {
    /** The website's lookup: a church in the trash is not found. */
    Optional<Church> findBySlugAndDeletedAtIsNull(String slug);

    /** The dashboard's lookup for changes: a church in the trash is not found (restore it first). */
    Optional<Church> findByIdAndDeletedAtIsNull(UUID id);

    /**
     * The church to save its form, its row locked (SELECT ... FOR UPDATE) until the transaction ends.
     * Two people saving at once: the second waits, and then finds a newer version.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Church> findWithLockByIdAndDeletedAtIsNull(UUID id);

    /** The website's list: every church that isn't in the trash. */
    List<Church> findByDeletedAtIsNull();

    /** The trash: every church with a deletion date, for the owners' Trash tab. */
    List<Church> findByDeletedAtIsNotNull();

    /** The churches trashed before cutoff, which the weekly housekeeping deletes for good. */
    List<Church> findByDeletedAtBefore(Instant cutoff);

    /** The website's list filtered by country (uppercase code, 'PT'). */
    List<Church> findByCountry_CodeAndDeletedAtIsNull(String countryCode);

    /** Whether the slug is taken, by a church in the trash too (the table's rule). */
    boolean existsBySlug(String slug);

    /** The church using the slug, in the trash or not: the dashboard says which when it's taken. */
    Optional<Church> findBySlug(String slug);
}
