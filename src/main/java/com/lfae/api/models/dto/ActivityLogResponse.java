package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.LoginRejectionReason;

import java.time.Instant;
import java.util.UUID;

/**
 * One line of the Activity page. userDisplayName is who did it, with their current name (null for
 * the system and for refused sign-ins); targetName is the name the target had at that moment.
 * attemptedEmail and reason are only filled on login_rejected.
 */
public record ActivityLogResponse(
        long id,
        Instant occurredAt,
        UUID userId,
        String userDisplayName,
        ActivityAction action,
        String attemptedEmail,
        LoginRejectionReason reason,
        String targetType,
        String targetId,
        String targetName) {
}
