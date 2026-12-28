package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.util.UUID;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * An event's texts in one language, all optional: they fall back to English, and the city to the event's
 * local name. An event at a church has no city here: the church has its own translations.
 */
@Entity
@Table(name = "event_translations")
public class EventTranslation implements Translation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false, updatable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "language_code", nullable = false, updatable = false)
    private Language language;

    @Column(name = "title", length = 150)
    private String title;

    @Column(name = "summary", length = 300)
    private String summary;

    @Column(name = "description")
    private String description;

    @Column(name = "city", length = 100)
    private String city;

    protected EventTranslation() {
    }

    public EventTranslation(Event event, Language language, String title, String summary, String description, String city) {
        this.event = event;
        this.language = language;
        setTexts(title, summary, description, city);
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

    public String getTitle() {
        return title;
    }

    /** One or two sentences, for the lists of events. */
    public String getSummary() {
        return summary;
    }

    /** Paragraphs are separated by a blank line. */
    public String getDescription() {
        return description;
    }

    public String getCity() {
        return city;
    }

    /** Blank texts become NULL. If all of them end up empty, remove the translation from the event instead. */
    public void setTexts(String title, String summary, String description, String city) {
        this.title = trimToNull(title);
        this.summary = trimToNull(summary);
        this.description = trimToNull(description);
        this.city = trimToNull(city);
    }
}
