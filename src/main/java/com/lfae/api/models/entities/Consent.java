package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * A person's permission to publish their data, recorded by a dashboard user. Its date, note and
 * church never change: a new email or phone adds a new consent and ends the old one; removing the
 * contact withdraws it. It outlives its church as proof, until the housekeeping deletes it.
 */
@Entity
@Table(name = "consents")
public class Consent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "purpose", length = 30, nullable = false, updatable = false)
    private ConsentPurpose purpose;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "church_id", updatable = false)
    private Church church;

    @Column(name = "given_at", nullable = false, updatable = false)
    private LocalDate givenAt;

    @Column(name = "note", length = 500, nullable = false, updatable = false)
    private String note;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Column(name = "recorded_by", updatable = false)
    private UUID recordedBy;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Column(name = "withdrawn_by")
    private UUID withdrawnBy;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "church_name", length = 150)
    private String churchName;

    protected Consent() {
    }

    private Consent(ConsentPurpose purpose, LocalDate givenAt, String note, UUID recordedBy, Instant now) {
        this.purpose = purpose;
        this.givenAt = givenAt;
        this.note = note.trim();
        this.recordedBy = Objects.requireNonNull(recordedBy, "Who recorded the consent");
        this.recordedAt = now;
    }

    /** A consent to publish a church's contact. The purpose and the church always go together. */
    public static Consent forChurchContact(Church church, LocalDate givenAt, String note, UUID recordedBy, Instant now) {
        Consent consent = new Consent(ConsentPurpose.CHURCH_CONTACT, givenAt, note, recordedBy, now);
        consent.church = Objects.requireNonNull(church, "The church whose contact this is");
        return consent;
    }

    public UUID getId() {
        return id;
    }

    public ConsentPurpose getPurpose() {
        return purpose;
    }

    public Church getChurch() {
        return church;
    }

    public LocalDate getGivenAt() {
        return givenAt;
    }

    public String getNote() {
        return note;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public UUID getRecordedBy() {
        return recordedBy;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }

    public UUID getWithdrawnBy() {
        return withdrawnBy;
    }

    public boolean isWithdrawn() {
        return withdrawnAt != null;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    /** The church's name, copied when it was deleted for good; null while the church exists. */
    public String getChurchName() {
        return churchName;
    }

    public boolean hasEnded() {
        return endedAt != null;
    }

    /** The contact stopped being published. The row stays, as a record of when it was allowed. */
    public void withdraw(UUID userId, Instant now) {
        this.withdrawnAt = now;
        this.withdrawnBy = Objects.requireNonNull(userId, "Who withdrew the consent");
        this.endedAt = now;
    }

    /** A newer consent replaced this one (a new email or phone): nobody withdrew it, it just stopped counting. */
    public void end(Instant now) {
        if (endedAt == null) {
            this.endedAt = now;
        }
    }

    /**
     * Its church is about to be deleted for good: keep its name, since the table then empties church_id,
     * and end it if it hadn't ended already.
     */
    public void keepAfterChurchPurge(String churchName, Instant now) {
        this.churchName = Objects.requireNonNull(churchName, "The church's name");
        end(now);
        // Only in memory (church_id isn't updatable): Hibernate refuses to save an entity pointing to a
        // deleted one, and the table's ON DELETE SET NULL empties the column itself
        this.church = null;
    }
}
