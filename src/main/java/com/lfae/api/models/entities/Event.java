package com.lfae.api.models.entities;

import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.lfae.api.utils.Translations;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * An event of the ministry, at a church or at a place of its own; its texts per language are in
 * translations. Days and times are the local ones of the place, so they carry no time zone.
 * DynamicUpdate: see {@link Church}.
 */
@Entity
@DynamicUpdate
@Table(name = "events")
public class Event {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "slug", length = 100, nullable = false)
    private String slug;

    /** Only published events are on the website. */
    @Column(name = "published", nullable = false)
    private boolean published = false;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "start_time")
    private LocalTime startTime;

    @Column(name = "end_time")
    private LocalTime endTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "church_id")
    private Church church;

    @Column(name = "venue", length = 150)
    private String venue;

    @Column(name = "address", length = 255)
    private String address;

    @Column(name = "city", length = 100)
    private String city;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "country_code")
    private Country country;

    @Column(name = "latitude", precision = 8, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "registration", length = 20, nullable = false)
    private RegistrationStatus registration = RegistrationStatus.COMING_SOON;

    @Column(name = "registration_url", length = 500)
    private String registrationUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    /** Goes up each time the event's form is saved; the cover doesn't move it. */
    @Column(name = "version", nullable = false)
    private int version = 1;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by")
    private UUID deletedBy;

    // Saved and deleted with the event: removing one from the list deletes its row
    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<EventTranslation> translations = new ArrayList<>();

    protected Event() {
    }

    /** A draft. It also needs a place before it's saved: setChurch or setOwnPlace. */
    public Event(String slug, LocalDate startDate, UUID createdBy, Instant now) {
        this.slug = slug;
        this.startDate = startDate;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedBy = createdBy;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getSlug() {
        return slug;
    }

    public boolean isPublished() {
        return published;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    /** The last day, or null for a one-day event: see {@link #lastDay()}. */
    public LocalDate getEndDate() {
        return endDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    /** The church where it takes place, or null when it has a place of its own. */
    public Church getChurch() {
        return church;
    }

    public String getVenue() {
        return venue;
    }

    public String getAddress() {
        return address;
    }

    public String getCity() {
        return city;
    }

    public Country getCountry() {
        return country;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public RegistrationStatus getRegistration() {
        return registration;
    }

    public String getRegistrationUrl() {
        return registrationUrl;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }

    public int getVersion() {
        return version;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public UUID getDeletedBy() {
        return deletedBy;
    }

    /** The texts per language; add or remove items here and saving the event saves them. */
    public List<EventTranslation> getTranslations() {
        return translations;
    }

    /** The day after which the event is over. */
    public LocalDate lastDay() {
        if (endDate == null) {
            return startDate;
        }
        return endDate;
    }

    /** The title in this language, or the slug when it has none: the activity log always needs a name. */
    public String titleOrSlug(String languageCode) {
        String title = Translations.in(translations, languageCode, EventTranslation::getTitle);
        if (title == null) {
            return slug;
        }
        return title;
    }

    /** The city of its own place in this language, or its local name: see {@link Church#cityIn}. Null at a church. */
    public String cityIn(String languageCode) {
        String translated = Translations.in(translations, languageCode, EventTranslation::getCity);
        if (translated != null) {
            return translated;
        }
        return city;
    }

    public boolean isInTrash() {
        return deletedAt != null;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public void setPublished(boolean published) {
        this.published = published;
    }

    /** An end date equal to the start is stored empty, so a one-day event is always written the same way. */
    public void setDates(LocalDate startDate, LocalDate endDate, LocalTime startTime, LocalTime endTime) {
        this.startDate = startDate;
        this.endDate = endDate;
        if (startDate.equals(endDate)) {
            this.endDate = null;
        }
        this.startTime = startTime;
        this.endTime = endTime;
    }

    /** It takes place at this church, so it has no place of its own any more. */
    public void setChurch(Church church) {
        this.church = Objects.requireNonNull(church, "The church where the event takes place");
        this.country = null;
        this.city = null;
        this.venue = null;
        this.address = null;
        setPosition(null, null);
    }

    /** It takes place somewhere else than a church; only the city and the country are required. */
    public void setOwnPlace(Country country, String city, String venue, String address) {
        this.church = null;
        this.country = country;
        this.city = city.trim();
        this.venue = trimToNull(venue);
        this.address = trimToNull(address);
    }

    /** Writes the city of its own place in this language, next to the texts it may already have. */
    public void translateCity(Language language, String city) {
        for (EventTranslation texts : translations) {
            if (texts.getLanguage().getCode().equals(language.getCode())) {
                texts.setTexts(texts.getTitle(), texts.getSummary(), texts.getDescription(), city);
                return;
            }
        }
        translations.add(new EventTranslation(this, language, null, null, null, city));
    }

    /** Where its own place is on the map: both numbers or neither. */
    public void setPosition(BigDecimal latitude, BigDecimal longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    /** The form's address is kept when registration closes, and dropped when none is needed. */
    public void setRegistration(RegistrationStatus registration, String url) {
        this.registration = registration;
        this.registrationUrl = trimToNull(url);
        if (registration == RegistrationStatus.NOT_NEEDED) {
            this.registrationUrl = null;
        }
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public void setUpdatedBy(UUID updatedBy) {
        this.updatedBy = updatedBy;
    }

    /** The form was saved: the ones opened before are now outdated. */
    public void nextVersion() {
        version++;
    }

    /** Hides the event from the website; an owner can restore it for 90 days. The user is required. */
    public void moveToTrash(UUID userId, Instant now) {
        this.deletedAt = now;
        this.deletedBy = Objects.requireNonNull(userId, "Who moved the event to the trash");
    }

    public void restore() {
        this.deletedAt = null;
        this.deletedBy = null;
    }
}
