package com.lfae.api.repositories;

import com.lfae.api.models.entities.EventImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** An event's cover. */
public interface EventImageRepository extends JpaRepository<EventImage, UUID> {
    /** An event has at most one. */
    Optional<EventImage> findByEvent_Id(UUID eventId);

    /** The covers of many events at once, for the website's list. */
    List<EventImage> findByEvent_IdIn(Collection<UUID> eventIds);
}
