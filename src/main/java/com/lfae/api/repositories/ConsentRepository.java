package com.lfae.api.repositories;

import com.lfae.api.models.entities.Consent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Reads and writes consents. */
public interface ConsentRepository extends JpaRepository<Consent, UUID> {
    /**
     * The newest consent recorded for a church's contact. It is the current one only if it isn't
     * withdrawn: an older row never counts, even if it wasn't withdrawn.
     */
    Optional<Consent> findFirstByChurch_IdOrderByRecordedAtDesc(UUID churchId);

    /** Every consent of a church, ended or not: deleting the church for good keeps them all. */
    List<Consent> findByChurch_Id(UUID churchId);

    /** Deletes the consents that ended before cutoff in one statement, for the weekly housekeeping; how many. */
    @Modifying
    @Query("delete from Consent consent where consent.endedAt < :cutoff")
    int deleteEndedBefore(@Param("cutoff") Instant cutoff);
}
