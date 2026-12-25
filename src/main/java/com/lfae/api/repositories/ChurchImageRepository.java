package com.lfae.api.repositories;

import com.lfae.api.models.entities.ChurchImage;
import com.lfae.api.models.entities.ImageKind;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** A church's cover and gallery. */
public interface ChurchImageRepository extends JpaRepository<ChurchImage, UUID> {
    /** The covers of many churches at once, for the website's list (pass ImageKind.COVER). */
    List<ChurchImage> findByChurch_IdInAndKind(Collection<UUID> churchIds, ImageKind kind);

    /** Pass ImageKind.COVER: a church has at most one. */
    Optional<ChurchImage> findByChurch_IdAndKind(UUID churchId, ImageKind kind);

    /** The gallery in the order chosen in the dashboard. */
    List<ChurchImage> findByChurch_IdAndKindOrderByPositionAsc(UUID churchId, ImageKind kind);

    /** For the gallery limit (about 20 photos) and the next free position. */
    long countByChurch_IdAndKind(UUID churchId, ImageKind kind);

    /** Every image of a church, cover included: deleting a church for good deletes them first. */
    List<ChurchImage> findByChurch_Id(UUID churchId);
}
