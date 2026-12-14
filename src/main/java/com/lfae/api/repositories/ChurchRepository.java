package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Reads and writes churches. The list queries come with the endpoints that need them (parts 3 and 4). */
public interface ChurchRepository extends JpaRepository<Church, UUID> {
    /** The website's lookup: a church in the trash is not found. */
    Optional<Church> findBySlugAndDeletedAtIsNull(String slug);

    /** Whether the slug is taken, by a church in the trash too (the table's rule). */
    boolean existsBySlug(String slug);

    /** The same check when editing: whether another church already uses the slug. */
    boolean existsBySlugAndIdNot(String slug, UUID id);
}
