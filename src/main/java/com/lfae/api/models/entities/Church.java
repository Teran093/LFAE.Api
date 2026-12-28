package com.lfae.api.models.entities;

import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import com.lfae.api.utils.Translations;

import static com.lfae.api.utils.Texts.trimToNull;

/**
 * A church or mission centre shown on the website; its names per language are in translations.
 * DynamicUpdate writes only the changed columns: a photo upload that read the church before someone
 * saved its form doesn't bring the old texts back.
 */
@Entity
@DynamicUpdate
@Table(name = "churches")
public class Church {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "type", length = 20, nullable = false)
    private ChurchType type;

    @Column(name = "slug", length = 100, nullable = false)
    private String slug;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "country_code", nullable = false)
    private Country country;

    @Column(name = "city", length = 100, nullable = false)
    private String city;

    @Column(name = "address", length = 255)
    private String address;

    @Column(name = "latitude", precision = 8, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "contact_name", length = 100)
    private String contactName;

    @Column(name = "contact_email", length = 254)
    private String contactEmail;

    @Column(name = "contact_phone", length = 30)
    private String contactPhone;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    /** Goes up each time the church's form is saved; photos don't move it. */
    @Column(name = "version", nullable = false)
    private int version = 1;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by")
    private UUID deletedBy;

    // Saved and deleted with the church: removing one from the list deletes its row
    @OneToMany(mappedBy = "church", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ChurchTranslation> translations = new ArrayList<>();

    // Managed inside the church form, so they are saved and deleted with it too
    @OneToMany(mappedBy = "church", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ChurchMeeting> meetings = new ArrayList<>();

    protected Church() {
    }

    public Church(ChurchType type, String slug, Country country, String city, UUID createdBy, Instant now) {
        this.type = type;
        this.slug = slug;
        this.country = country;
        setCity(city);
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedBy = createdBy;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public ChurchType getType() {
        return type;
    }

    public String getSlug() {
        return slug;
    }

    public Country getCountry() {
        return country;
    }

    public String getCity() {
        return city;
    }

    public String getAddress() {
        return address;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public String getContactName() {
        return contactName;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public String getContactPhone() {
        return contactPhone;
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

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public UUID getDeletedBy() {
        return deletedBy;
    }

    /** The names per language; add or remove items here and saving the church saves them. */
    public List<ChurchTranslation> getTranslations() {
        return translations;
    }

    /** The weekly meetings; add or remove items here and saving the church saves them. */
    public List<ChurchMeeting> getMeetings() {
        return meetings;
    }

    /**
     * The name in this language, or the city when it has none: a church saved before that language was
     * the default may lack it, and the activity log and the dashboard's lists always need a name.
     */
    public String nameOrCity(String languageCode) {
        String name = Translations.in(translations, languageCode, ChurchTranslation::getName);
        if (name == null) {
            return city;
        }
        return name;
    }

    /**
     * The city in this language only where one was written ("Lisbon"); otherwise the local name ("Lisboa"),
     * never the English one: a Spanish visitor reads "Lisboa", not "Lisbon".
     */
    public String cityIn(String languageCode) {
        String translated = Translations.in(translations, languageCode, ChurchTranslation::getCity);
        if (translated != null) {
            return translated;
        }
        return city;
    }

    public boolean isInTrash() {
        return deletedAt != null;
    }

    public void setType(ChurchType type) {
        this.type = type;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public void setCountry(Country country) {
        this.country = country;
    }

    public void setCity(String city) {
        this.city = city.trim();
    }

    public void setAddress(String address) {
        this.address = trimToNull(address);
    }

    /** Both numbers or neither, as the table requires: a church without them has no map marker. */
    public void setPosition(BigDecimal latitude, BigDecimal longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    /** The email is stored lowercase. The API checks the consent before calling this. */
    public void setContact(String name, String email, String phone) {
        this.contactName = trimToNull(name);
        String cleanEmail = trimToNull(email);
        if (cleanEmail != null) {
            cleanEmail = cleanEmail.toLowerCase(Locale.ROOT);
        }
        this.contactEmail = cleanEmail;
        this.contactPhone = trimToNull(phone);
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public void setUpdatedBy(UUID updatedBy) {
        this.updatedBy = updatedBy;
    }

    public int getVersion() {
        return version;
    }

    /** The form was saved: the ones opened before are now outdated. */
    public void nextVersion() {
        version++;
    }

    /** Hides the church from the website; an owner can restore it for 90 days. The user is required. */
    public void moveToTrash(UUID userId, Instant now) {
        this.deletedAt = now;
        this.deletedBy = Objects.requireNonNull(userId, "Who moved the church to the trash");
    }

    public void restore() {
        this.deletedAt = null;
        this.deletedBy = null;
    }
}
