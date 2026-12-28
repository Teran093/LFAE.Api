package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.util.Objects;
import java.util.UUID;

/** Puts an image on an event as its cover. The table allows one per event, and an image belongs to one event only. */
@Entity
@Table(name = "event_images")
public class EventImage {
    // The image's own id is the key, so the same image can't be linked twice
    @Id
    @Column(name = "image_id", nullable = false, updatable = false)
    private UUID imageId;

    // @MapsId fills imageId from this image when saving
    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "image_id")
    private Image image;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false, updatable = false)
    private Event event;

    protected EventImage() {
    }

    public EventImage(Event event, Image image) {
        this.event = Objects.requireNonNull(event, "The event the image belongs to");
        this.image = Objects.requireNonNull(image, "The image");
    }

    public UUID getImageId() {
        return imageId;
    }

    public Image getImage() {
        return image;
    }

    public Event getEvent() {
        return event;
    }
}
