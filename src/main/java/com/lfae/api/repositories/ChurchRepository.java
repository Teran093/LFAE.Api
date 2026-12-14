package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Reads and writes churches. The dashboard's list queries come with part 4. */
public interface ChurchRepository extends JpaRepository<Church, UUID> {
    /** The website's lookup: a church in the trash is not found. */
    Optional<Church> findBySlugAndDeletedAtIsNull(String slug);

    /** The website's list: every church that isn't in the trash. */
    List<Church> findByDeletedAtIsNull();

    /** The website's list filtered by country (uppercase code, 'PT'). */
    List<Church> findByCountry_CodeAndDeletedAtIsNull(String countryCode);

    /** Whether the slug is taken, by a church in the trash too (the table's rule). */
    boolean existsBySlug(String slug);

    /** The same check when editing: whether another church already uses the slug. */
    boolean existsBySlugAndIdNot(String slug, UUID id);
}
