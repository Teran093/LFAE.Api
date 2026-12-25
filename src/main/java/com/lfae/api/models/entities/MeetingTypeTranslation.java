package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.util.UUID;

/** A meeting type's name in one language. Two types can't share a name in a language (the table checks it). */
@Entity
@Table(name = "meeting_type_translations")
public class MeetingTypeTranslation implements Translation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_type_id", nullable = false, updatable = false)
    private MeetingType meetingType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "language_code", nullable = false, updatable = false)
    private Language language;

    @Column(name = "name", length = 100, nullable = false)
    private String name;

    protected MeetingTypeTranslation() {
    }

    public MeetingTypeTranslation(MeetingType meetingType, Language language, String name) {
        this.meetingType = meetingType;
        this.language = language;
        setName(name);
    }

    public UUID getId() {
        return id;
    }

    public MeetingType getMeetingType() {
        return meetingType;
    }

    public Language getLanguage() {
        return language;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name.trim();
    }
}
