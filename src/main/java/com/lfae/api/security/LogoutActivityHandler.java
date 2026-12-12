package com.lfae.api.security;

import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.repositories.ActivityLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;

import java.time.Clock;

/**
 * Records a sign-out in activity_log. Runs before Spring's own handler deletes the session, so it
 * still knows who is leaving. Not a bean: SecurityConfig creates it.
 */
public class LogoutActivityHandler implements LogoutHandler {
    private final ActivityLogRepository activityLogRepository;
    private final Clock clock;

    public LogoutActivityHandler(ActivityLogRepository activityLogRepository, Clock clock) {
        this.activityLogRepository = activityLogRepository;
        this.clock = clock;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, @Nullable Authentication authentication) {
        // Null when nobody was signed in: there is no one to record
        if (authentication != null && authentication.getPrincipal() instanceof LfaeUser user) {
            activityLogRepository.save(ActivityLog.logout(user.id(), clock.instant()));
        }
    }
}
