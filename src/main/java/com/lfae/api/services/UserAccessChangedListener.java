package com.lfae.api.services;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Ends a user's sessions after a change that removes their access. */
@Component
public class UserAccessChangedListener {
    private final UserSessionService userSessionService;

    public UserAccessChangedListener(UserSessionService userSessionService) {
        this.userSessionService = userSessionService;
    }

    /**
     * Only after the commit: ending them earlier, a failed change would still sign the person out, or
     * a login in between would save a session the change should have ended. Spring skips this listener
     * if the change rolls back, and also if it is published outside a transaction (silently).
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void endSessions(UserAccessChanged event) {
        userSessionService.endAllSessions(event.userId());
    }
}
