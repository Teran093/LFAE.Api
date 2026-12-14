package com.lfae.api.repositories;

import com.lfae.api.models.entities.Consent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Reads and writes consents. */
public interface ConsentRepository extends JpaRepository<Consent, UUID> {
    /**
     * The newest consent recorded for a church's contact. It is the current one only if it isn't
     * withdrawn: an older row never counts, even if it wasn't withdrawn.
     */
    Optional<Consent> findFirstByChurch_IdOrderByRecordedAtDesc(UUID churchId);
}
