package com.lfae.api.repositories;

import com.lfae.api.models.entities.Image;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/** Reads and writes the data of image files; churches and events link them through their own tables. */
public interface ImageRepository extends JpaRepository<Image, UUID> {
}
