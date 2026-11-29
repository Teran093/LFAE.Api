package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.util.UUID;

/** Texts of an event in one language. */
@Entity
@Table(name = "event_translations")
public class EventTranslation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "language_code", nullable = false)
    private Language language;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    // TODO: expose the invitation letter fields with the invitation letters feature
    @Column(name = "invitation_pdf_url", length = 500)
    private String invitationPdfUrl;

    @Column(name = "invitation_content", columnDefinition = "text")
    private String invitationContent;

    protected EventTranslation() {
    }

    public EventTranslation(Event event, Language language, String name, String description) {
        this.event = event;
        this.language = language;
        this.name = name;
        this.description = description;
    }

    public UUID getId() {
        return id;
    }

    public Event getEvent() {
        return event;
    }

    public Language getLanguage() {
        return language;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
