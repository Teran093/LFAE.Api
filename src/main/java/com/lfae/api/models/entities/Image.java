package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The data of an image file kept in storage (R2). Never changed: replacing a photo uploads a new
 * file with a new id, so browsers can cache each one forever. Only its texts can be edited.
 */
@Entity
@Table(name = "images")
public class Image {
    /** The only format accepted: the dashboard converts every upload to WebP. */
    public static final String WEBP = "image/webp";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "storage_key", length = 200, nullable = false, updatable = false)
    private String storageKey;

    @Column(name = "content_type", length = 30, nullable = false, updatable = false)
    private String contentType;

    @Column(name = "width", nullable = false, updatable = false)
    private int width;

    @Column(name = "height", nullable = false, updatable = false)
    private int height;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private int sizeBytes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    // Saved and deleted with the image: removing one from the list deletes its row
    @OneToMany(mappedBy = "image", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ImageTranslation> translations = new ArrayList<>();

    protected Image() {
    }

    /** The file is already in storage under storageKey; this records what the API checked in it. */
    public Image(String storageKey, String contentType, int width, int height, int sizeBytes, UUID createdBy, Instant now) {
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.width = width;
        this.height = height;
        this.sizeBytes = sizeBytes;
        this.createdBy = createdBy;
        this.createdAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getContentType() {
        return contentType;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getSizeBytes() {
        return sizeBytes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    /** The alt text and caption per language; add or remove items here and saving the image saves them. */
    public List<ImageTranslation> getTranslations() {
        return translations;
    }
}
