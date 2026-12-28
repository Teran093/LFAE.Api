package com.lfae.api.repositories;

import com.lfae.api.models.entities.EventImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** An event's cover. */
public interface EventImageRepository extends JpaRepository<EventImage, UUID> {
    /** An event has at most one. */
    Optional<EventImage> findByEvent_Id(UUID eventId);
}
