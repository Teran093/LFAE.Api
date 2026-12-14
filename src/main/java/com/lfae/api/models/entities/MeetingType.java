package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A kind of meeting from the shared catalog ("Youth meeting"); it is only its names per language. */
@Entity
@Table(name = "meeting_types")
public class MeetingType {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    // Saved and deleted with the type: removing one from the list deletes its row
    @OneToMany(mappedBy = "meetingType", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MeetingTypeTranslation> translations = new ArrayList<>();

    public MeetingType() {
    }

    public UUID getId() {
        return id;
    }

    /** The names per language; add or remove items here and saving the type saves them. */
    public List<MeetingTypeTranslation> getTranslations() {
        return translations;
    }
}
