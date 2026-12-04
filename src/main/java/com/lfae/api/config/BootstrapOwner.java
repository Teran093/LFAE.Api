package com.lfae.api.config;

import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

/**
 * Creates the first owner at startup from {@code LFAE_BOOTSTRAP_OWNER_EMAIL}, so a new database
 * isn't locked: only owners can add users. Does nothing once an owner exists.
 */
@Component
public class BootstrapOwner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(BootstrapOwner.class);

    private final UserRepository userRepository;
    private final ActivityLogRepository activityLogRepository;
    private final Clock clock;
    private final String bootstrapOwnerEmail;

    public BootstrapOwner(
            UserRepository userRepository,
            ActivityLogRepository activityLogRepository,
            Clock clock,
            @Value("${lfae.bootstrap-owner-email}") String bootstrapOwnerEmail
    ) {
        this.userRepository = userRepository;
        this.activityLogRepository = activityLogRepository;
        this.clock = clock;
        this.bootstrapOwnerEmail = bootstrapOwnerEmail;
    }

    /** The user and its log line are saved together, or neither is. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRole(Role.OWNER)) {
            return;
        }

        // The email is never logged: logs end up in Cloud Run, and it's personal data
        if (bootstrapOwnerEmail.isBlank()) {
            log.warn("There is no owner and LFAE_BOOTSTRAP_OWNER_EMAIL is empty: nobody can sign in to the dashboard");
            return;
        }

        // Normalized like LoginService does, so the first login finds this user by email
        String email = bootstrapOwnerEmail.trim().toLowerCase(Locale.ROOT);
        int at = email.indexOf('@');
        if (at <= 0) {
            log.warn("LFAE_BOOTSTRAP_OWNER_EMAIL doesn't look like an email: no owner was created");
            return;
        }

        // Promoting an existing user to owner would be a role change nobody decided
        if (userRepository.findByEmail(email).isPresent()) {
            log.warn("LFAE_BOOTSTRAP_OWNER_EMAIL is already a user without the owner role: nothing was changed");
            return;
        }

        // One instant for both rows. Google gives us no name: the part before the @, editable later
        Instant now = Instant.now(clock);
        String displayName = email.substring(0, at);

        // createdBy and the log line's actor are null: the system did it
        User owner = userRepository.save(new User(email, displayName, Role.OWNER, null, now));
        activityLogRepository.save(ActivityLog.userCreated(null, owner.getId(), displayName, now));

        log.info("Created the first owner from LFAE_BOOTSTRAP_OWNER_EMAIL");
    }
}
