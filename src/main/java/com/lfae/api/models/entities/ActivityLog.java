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
