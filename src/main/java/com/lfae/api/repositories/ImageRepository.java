package com.lfae.api.repositories;

import com.lfae.api.models.entities.Image;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

/** Reads and writes the data of image files; churches and events link them through their own tables. */
public interface ImageRepository extends JpaRepository<Image, UUID> {
    @Query("SELECT i.storageKey FROM Image i")
    List<String> findAllStorageKeys();
}
