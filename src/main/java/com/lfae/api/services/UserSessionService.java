package com.lfae.api.services;

import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Ends a user's sessions on every device at once: for "sign out on every device", deactivation and
 * role changes (the role is stored in the session, so it only changes when the session ends).
 */
@Service
public class UserSessionService {
    private final FindByIndexNameSessionRepository<? extends Session> sessionRepository;

    public UserSessionService(FindByIndexNameSessionRepository<? extends Session> sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    /**
     * Deletes all the user's sessions, the current one included. Spring Session deletes them in its
     * own new transaction, so they stay deleted even if the caller's transaction later fails: call
     * it after the change that requires it has been saved.
     */
    public void endAllSessions(UUID userId) {
        // Must match LfaeUser.getName(), which Spring Session stores in PRINCIPAL_NAME
        String principalName = userId.toString();

        sessionRepository.findByPrincipalName(principalName).keySet().forEach(sessionRepository::deleteById);
    }
}
