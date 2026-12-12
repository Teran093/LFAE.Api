package com.lfae.api.services;

import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.LoginRejectionReason;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * Decides whether a Google account may sign in and as which user, and logs every attempt.
 */
@Service
@Transactional(readOnly = true)
public class LoginService {
    private final UserRepository userRepository;
    private final ActivityLogRepository activityLogRepository;
    private final Clock clock;

    public LoginService(UserRepository userRepo, ActivityLogRepository activityLogRepo, Clock clock) {
        this.userRepository = userRepo;
        this.activityLogRepository = activityLogRepo;
        this.clock = clock;
    }

    /**
     * Matches a Google account to a user: first by its stable {@code sub}, then, on the first login
     * only, by its verified email. The rules are in RESTRUCTURE.md ("How a Google login is matched").
     */
    @Transactional
    public LoginResult login(String googleSubject, String email, boolean emailVerified) {
        String normalizedEmail = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        Instant now = Instant.now(clock);

        Optional<User> foundSubjectUser = userRepository.findByGoogleSubject(googleSubject);
        if (foundSubjectUser.isPresent()) {
            User user = foundSubjectUser.get();
            if (!user.isActive()) {
                return reject(normalizedEmail, LoginRejectionReason.DEACTIVATED, now);
            }

            updateChangedEmail(user, normalizedEmail, emailVerified);
            return accept(user, now);
        }

        // Linking by email trusts it, so only an email Google has verified can link an account
        if (!emailVerified || normalizedEmail == null) {
            return reject(normalizedEmail, LoginRejectionReason.EMAIL_UNVERIFIED, now);
        }
        Optional<User> foundEmailUser = userRepository.findByEmail(normalizedEmail);
        if (foundEmailUser.isEmpty()) {
            return reject(normalizedEmail, LoginRejectionReason.NOT_REGISTERED, now);
        }

        User emailUser = foundEmailUser.get();
        // Linked to another Google account (if it were this one, the sub lookup would have found it)
        if (emailUser.getGoogleSubject() != null) {
            return reject(normalizedEmail, LoginRejectionReason.ACCOUNT_MISMATCH, now);
        }
        if (!emailUser.isActive()) {
            return reject(normalizedEmail, LoginRejectionReason.DEACTIVATED, now);
        }

        emailUser.setGoogleSubject(googleSubject);
        return accept(emailUser, now);
    }

    /** Follows an email change made at Google, unless it's unverified or another user already has it. */
    private void updateChangedEmail(User user, String email, boolean emailVerified) {
        if (!emailVerified) {
            return;
        }
        if (email == null || email.equals(user.getEmail())) {
            return;
        }
        if (userRepository.findByEmail(email).isPresent()) {
            return;
        }
        user.setEmail(email);
    }

    private LoginResult accept(User user, Instant now) {
        user.setLastLoginAt(now);
        ActivityLog loginLog = ActivityLog.login(user.getId(), now);
        activityLogRepository.save(loginLog);

        return new LoginResult.Accepted(user.getId(), user.getRole());
    }

    private LoginResult reject(String attemptedEmail, LoginRejectionReason reason, Instant now) {
        ActivityLog loginRejectedLog = ActivityLog.loginRejected(attemptedEmail, reason, now);
        activityLogRepository.save(loginRejectedLog);

        return new LoginResult.Rejected(reason);
    }

}
