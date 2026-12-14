package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * A person's permission to publish their data, recorded by a dashboard user. Never edited: a new
 * email or phone adds a new consent, and removing the contact withdraws the current one.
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

    /** The contact stopped being published. The row stays, as a record of when it was allowed. */
    public void withdraw(UUID userId, Instant now) {
        this.withdrawnAt = now;
        this.withdrawnBy = Objects.requireNonNull(userId, "Who withdrew the consent");
    }
}
