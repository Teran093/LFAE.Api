package com.lfae.api.repositories;

import com.lfae.api.models.entities.Event;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/** Reads and writes events. */
public interface EventRepository extends JpaRepository<Event, UUID> {
}
