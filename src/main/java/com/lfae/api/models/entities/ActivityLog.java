package com.lfae.api.models.entities;

import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/**
 * One line of who did what in the dashboard. Never edited; build lines with the static factories,
 * which only allow the column combinations the table accepts.
 */
@Entity
@Table(name = "activity_log")
@Immutable
public class ActivityLog {
    // What target_type stores. Plain strings: a new module adds its own without a migration,
    // plus its noun in LFAE.Client's activity-labels.ts
    private static final String TARGET_USER = "user";
    private static final String TARGET_LANGUAGE = "language";
    private static final String TARGET_CHURCH = "church";
    private static final String TARGET_MEETING_TYPE = "meeting_type";
    private static final String TARGET_COUNTRY = "country";
    private static final String TARGET_EVENT = "event";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "attempted_email", length = 254)
    private String attemptedEmail;

    @Column(name = "action", length = 30, nullable = false)
    private ActivityAction action;

    @Column(name = "reason", length = 30)
    private LoginRejectionReason reason;

    @Column(name = "target_type", length = 30)
    private String targetType;

    @Column(name = "target_id", length = 36)
    private String targetId;

    @Column(name = "target_name", length = 200)
    private String targetName;

    protected ActivityLog() {
    }

    private ActivityLog(Instant occurredAt, UUID userId, String attemptedEmail, ActivityAction action, LoginRejectionReason reason, String targetType, String targetId, String targetName) {
        this.occurredAt = occurredAt;
        this.userId = userId;
        this.attemptedEmail = attemptedEmail;
        this.action = action;
        this.reason = reason;
        this.targetType = targetType;
        this.targetId = targetId;
        this.targetName = targetName;
    }

    /** A successful sign-in by this user. */
    public static ActivityLog login(UUID userId, Instant now) {
        return new ActivityLog(now, userId, null, ActivityAction.LOGIN, null, null, null, null);
    }

    /** A refused sign-in: no user id, only the email Google sent and why it was refused. */
    public static ActivityLog loginRejected(String attemptedEmail, LoginRejectionReason reason, Instant now) {
        return new ActivityLog(now, null, attemptedEmail, ActivityAction.LOGIN_REJECTED, reason, null, null, null);
    }

    /** This user signed out of one session. */
    public static ActivityLog logout(UUID userId, Instant now) {
        return new ActivityLog(now, userId, null, ActivityAction.LOGOUT, null, null, null, null);
    }

    /**
     * A new dashboard user. {@code actorId} is who created it, {@code null} for the system (the first
     * owner); the name is kept as it was then, even if it changes later.
     */
    public static ActivityLog userCreated(UUID actorId, UUID createdUserId, String createdUserName, Instant now) {
        return onUser(actorId, ActivityAction.CREATE, createdUserId, createdUserName, now);
    }

    /** A user's role changed; {@code actorId} is {@code null} for the system. No before/after values. */
    public static ActivityLog roleChanged(UUID actorId, UUID userId, String userName, Instant now) {
        return onUser(actorId, ActivityAction.ROLE_CHANGE, userId, userName, now);
    }

    /** All of a user's sessions were ended; {@code actorId} is the user themselves, or an owner (6.6). */
    public static ActivityLog sessionsRevoked(UUID actorId, UUID userId, String userName, Instant now) {
        return onUser(actorId, ActivityAction.SESSIONS_REVOKE, userId, userName, now);
    }

    /** A user's name or email was edited. One line however many fields changed; no before/after values. */
    public static ActivityLog userUpdated(UUID actorId, UUID userId, String userName, Instant now) {
        return onUser(actorId, ActivityAction.UPDATE, userId, userName, now);
    }

    /** A user was deactivated: they can't sign in, and their sessions are ended. */
    public static ActivityLog userDeactivated(UUID actorId, UUID userId, String userName, Instant now) {
        return onUser(actorId, ActivityAction.DEACTIVATE, userId, userName, now);
    }

    /** A user's Google account was unlinked; their next sign-in links one again by email. */
    public static ActivityLog googleUnlinked(UUID actorId, UUID userId, String userName, Instant now) {
        return onUser(actorId, ActivityAction.GOOGLE_UNLINK, userId, userName, now);
    }

    /** A deactivated user was made active again; {@code actorId} is {@code null} for the system. */
    public static ActivityLog userActivated(UUID actorId, UUID userId, String userName, Instant now) {
        return onUser(actorId, ActivityAction.ACTIVATE, userId, userName, now);
    }

    /** A language was turned on. Its id is its code ('es'). */
    public static ActivityLog languageActivated(UUID actorId, String code, String languageName, Instant now) {
        return onLanguage(actorId, ActivityAction.ACTIVATE, code, languageName, now);
    }

    /** A language was turned off. */
    public static ActivityLog languageDeactivated(UUID actorId, String code, String languageName, Instant now) {
        return onLanguage(actorId, ActivityAction.DEACTIVATE, code, languageName, now);
    }

    /** A language became the default. One line, even if that also turned it on. */
    public static ActivityLog defaultLanguageChanged(UUID actorId, String code, String languageName, Instant now) {
        return onLanguage(actorId, ActivityAction.DEFAULT_CHANGE, code, languageName, now);
    }

    private static ActivityLog onLanguage(UUID actorId, ActivityAction action, String code, String languageName, Instant now) {
        return new ActivityLog(now, actorId, null, action, null, TARGET_LANGUAGE, code, languageName);
    }

    /** A country was added. Its id is its code ('BE'); its name is the one in the default language. */
    public static ActivityLog countryCreated(UUID actorId, String code, String countryName, Instant now) {
        return new ActivityLog(now, actorId, null, ActivityAction.CREATE, null, TARGET_COUNTRY, code, countryName);
    }

    /** A country's names were changed. One line however many languages changed. */
    public static ActivityLog countryUpdated(UUID actorId, String code, String countryName, Instant now) {
        return new ActivityLog(now, actorId, null, ActivityAction.UPDATE, null, TARGET_COUNTRY, code, countryName);
    }

    /** A country was deleted, with its names. It had no churches: those keep a country from being deleted. */
    public static ActivityLog countryDeleted(UUID actorId, String code, String countryName, Instant now) {
        return new ActivityLog(now, actorId, null, ActivityAction.DELETE, null, TARGET_COUNTRY, code, countryName);
    }

    /** A church was added. Its name is the one in the default language, as it was then. */
    public static ActivityLog churchCreated(UUID actorId, UUID churchId, String churchName, Instant now) {
        return onChurch(actorId, ActivityAction.CREATE, churchId, churchName, now);
    }

    /** A church's form was saved with changes. One line however many fields changed. */
    public static ActivityLog churchUpdated(UUID actorId, UUID churchId, String churchName, Instant now) {
        return onChurch(actorId, ActivityAction.UPDATE, churchId, churchName, now);
    }

    /** A church was moved to the trash. Deleting it for good will be a PURGE line. */
    public static ActivityLog churchTrashed(UUID actorId, UUID churchId, String churchName, Instant now) {
        return onChurch(actorId, ActivityAction.DELETE, churchId, churchName, now);
    }

    /** A meeting type was added to the catalog. Its name is the one in the default language. */
    public static ActivityLog meetingTypeCreated(UUID actorId, UUID typeId, String typeName, Instant now) {
        return onMeetingType(actorId, ActivityAction.CREATE, typeId, typeName, now);
    }

    /** A meeting type's names were changed. One line however many languages changed. */
    public static ActivityLog meetingTypeUpdated(UUID actorId, UUID typeId, String typeName, Instant now) {
        return onMeetingType(actorId, ActivityAction.UPDATE, typeId, typeName, now);
    }

    /** A meeting type left the catalog, deleted or replaced by another one. There's no trash for types. */
    public static ActivityLog meetingTypeDeleted(UUID actorId, UUID typeId, String typeName, Instant now) {
        return onMeetingType(actorId, ActivityAction.DELETE, typeId, typeName, now);
    }

    private static ActivityLog onMeetingType(UUID actorId, ActivityAction action, UUID typeId, String typeName, Instant now) {
        return new ActivityLog(now, actorId, null, action, null, TARGET_MEETING_TYPE, typeId.toString(), typeName);
    }

    /** A church came back from the trash, as it was. */
    public static ActivityLog churchRestored(UUID actorId, UUID churchId, String churchName, Instant now) {
        return onChurch(actorId, ActivityAction.RESTORE, churchId, churchName, now);
    }

    /** A church was deleted for good. {@code actorId} is {@code null} when the housekeeping did it after 90 days. */
    public static ActivityLog churchPurged(UUID actorId, UUID churchId, String churchName, Instant now) {
        return onChurch(actorId, ActivityAction.PURGE, churchId, churchName, now);
    }

    private static ActivityLog onChurch(UUID actorId, ActivityAction action, UUID churchId, String churchName, Instant now) {
        return new ActivityLog(now, actorId, null, action, null, TARGET_CHURCH, churchId.toString(), churchName);
    }

    /** An event was added, as a draft. Its title is the one in the default language, as it was then. */
    public static ActivityLog eventCreated(UUID actorId, UUID eventId, String title, Instant now) {
        return onEvent(actorId, ActivityAction.CREATE, eventId, title, now);
    }

    /** An event's form was saved with changes. One line however many fields changed. */
    public static ActivityLog eventUpdated(UUID actorId, UUID eventId, String title, Instant now) {
        return onEvent(actorId, ActivityAction.UPDATE, eventId, title, now);
    }

    /** An event was put on the website. */
    public static ActivityLog eventPublished(UUID actorId, UUID eventId, String title, Instant now) {
        return onEvent(actorId, ActivityAction.PUBLISH, eventId, title, now);
    }

    /** An event was taken off the website, back to a draft. */
    public static ActivityLog eventUnpublished(UUID actorId, UUID eventId, String title, Instant now) {
        return onEvent(actorId, ActivityAction.UNPUBLISH, eventId, title, now);
    }

    /** An event was moved to the trash. Deleting it for good will be a PURGE line. */
    public static ActivityLog eventTrashed(UUID actorId, UUID eventId, String title, Instant now) {
        return onEvent(actorId, ActivityAction.DELETE, eventId, title, now);
    }

    /** An event came back from the trash, as it was. */
    public static ActivityLog eventRestored(UUID actorId, UUID eventId, String title, Instant now) {
        return onEvent(actorId, ActivityAction.RESTORE, eventId, title, now);
    }

    /** An event was deleted for good. {@code actorId} is {@code null} when the housekeeping did it after 90 days. */
    public static ActivityLog eventPurged(UUID actorId, UUID eventId, String title, Instant now) {
        return onEvent(actorId, ActivityAction.PURGE, eventId, title, now);
    }

    private static ActivityLog onEvent(UUID actorId, ActivityAction action, UUID eventId, String title, Instant now) {
        return new ActivityLog(now, actorId, null, action, null, TARGET_EVENT, eventId.toString(), title);
    }

    // Every action on a user has the same shape: who did it, and the user as the target
    private static ActivityLog onUser(UUID actorId, ActivityAction action, UUID userId, String userName, Instant now) {
        return new ActivityLog(now, actorId, null, action, null, TARGET_USER, userId.toString(), userName);
    }

    public Long getId() {
        return id;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getAttemptedEmail() {
        return attemptedEmail;
    }

    public ActivityAction getAction() {
        return action;
    }

    public LoginRejectionReason getReason() {
        return reason;
    }

    public String getTargetType() {
        return targetType;
    }

    public String getTargetId() {
        return targetId;
    }

    public String getTargetName() {
        return targetName;
    }
}
