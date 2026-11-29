package com.lfae.api.models.entities;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Language-independent data of an event. Its texts live in {@link EventTranslation}. */
@Entity
@Table(name = "events")
public class Event {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @CreationTimestamp
    @Column(name = "creation_date", nullable = false, updatable = false)
    private Instant creationDate;

    /** Stored in UTC; shown in {@link #timeZone}. */
    @Column(name = "start_date", nullable = false)
    private Instant startDate;

    @Column(name = "end_date")
    private Instant endDate;

    /** IANA zone where the event takes place, e.g. "Europe/Madrid". */
    @Column(name = "time_zone", length = 50, nullable = false)
    private String timeZone = "UTC";

    /** Only active events are shown on the public site. */
    @Column(name = "active", nullable = false)
    private boolean active = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "country_code")
    private Country country;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "address")
    private String address;

    // TODO: Make GPS Position properties

    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, orphanRemoval = true)
    private final List<EventTranslation> translations = new ArrayList<>();

    public Event() {
    }

    public List<EventTranslation> getTranslations() {
        return Collections.unmodifiableList(translations);
    }

    /**
     * Updates the translation for that language, or adds it. Existing rows are updated in place:
     * Hibernate inserts before it deletes, so remove + re-add would break the unique constraint.
     */
    public void putTranslation(Language language, String name, String description) {
        translations.stream()
                .filter(t -> t.getLanguage().getCode().equals(language.getCode()))
                .findFirst()
                .ifPresentOrElse(t -> {
                    t.setName(name);
                    t.setDescription(description);
                }, () -> translations.add(new EventTranslation(this, language, name, description)));
    }

    /** Deletes the translations whose language isn't in the given codes. */
    public void retainTranslations(Set<String> languageCodes) {
        translations.removeIf(t -> !languageCodes.contains(t.getLanguage().getCode()));
    }

    public UUID getId() {
        return id;
    }

    public Instant getCreationDate() {
        return creationDate;
    }

    public Instant getStartDate() {
        return startDate;
    }

    public void setStartDate(Instant startDate) {
        this.startDate = startDate;
    }

    public Instant getEndDate() {
        return endDate;
    }

    public void setEndDate(Instant endDate) {
        this.endDate = endDate;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public void setTimeZone(String timeZone) {
        this.timeZone = timeZone;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Country getCountry() {
        return country;
    }

    public void setCountry(Country country) {
        this.country = country;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }
}
