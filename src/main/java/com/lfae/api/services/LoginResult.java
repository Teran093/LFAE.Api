package com.lfae.api.services;

import com.lfae.api.models.entities.LoginRejectionReason;
import com.lfae.api.models.entities.Role;

import java.util.UUID;

/** How a Google login ended. Returned, not thrown, so a rejection's activity log line is committed. */
public sealed interface LoginResult {
    /** The person may sign in as this user. */
    record Accepted(UUID userId, Role role) implements LoginResult {
    }

    /** The person may not sign in; the reason is only for the activity log. */
    record Rejected(LoginRejectionReason reason) implements LoginResult {
    }
}
