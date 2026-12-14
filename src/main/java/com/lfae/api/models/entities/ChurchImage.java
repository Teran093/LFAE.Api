package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.util.Objects;
import java.util.UUID;

/** Puts an image on a church: as its cover, or in its gallery at a position. An image belongs to one church only. */
@Entity
@Table(name = "church_images")
public class ChurchImage {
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
    @JoinColumn(name = "church_id", nullable = false, updatable = false)
    private Church church;

    @Column(name = "kind", length = 10, nullable = false)
    private ImageKind kind;

    // smallint in the table, hence Short; empty for the cover
    @Column(name = "position")
    private Short position;

    protected ChurchImage() {
    }

    private ChurchImage(Church church, Image image, ImageKind kind, Short position) {
        this.church = Objects.requireNonNull(church, "The church the image belongs to");
        this.image = Objects.requireNonNull(image, "The image");
        this.kind = kind;
        this.position = position;
    }

    /** The church's cover. The table allows only one per church. */
    public static ChurchImage cover(Church church, Image image) {
        return new ChurchImage(church, image, ImageKind.COVER, null);
    }

    /** A gallery photo; position 0 is shown first. */
    public static ChurchImage galleryPhoto(Church church, Image image, int position) {
        return new ChurchImage(church, image, ImageKind.GALLERY, (short) position);
    }

    public UUID getImageId() {
        return imageId;
    }

    public Image getImage() {
        return image;
    }

    public Church getChurch() {
        return church;
    }

    public ImageKind getKind() {
        return kind;
    }

    public Short getPosition() {
        return position;
    }

    /** Reordering the gallery. Positions may clash in between: the table checks them only at the commit. */
    public void setPosition(int position) {
        this.position = (short) position;
    }
}
