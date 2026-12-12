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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * Creates the first owner at startup from {@code LFAE_BOOTSTRAP_OWNER_EMAIL}, so a new database
 * isn't locked: only owners can add users. Does nothing once an owner exists.
 */
@Component
public class BootstrapOwner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(BootstrapOwner.class);

    // The users table's limits: email VARCHAR(254), display_name (the part before the @) VARCHAR(100)
    private static final int MAX_EMAIL_LENGTH = 254;
    private static final int MAX_DISPLAY_NAME_LENGTH = 100;

    private final UserRepository userRepository;
    private final ActivityLogRepository activityLogRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final String bootstrapOwnerEmail;

    public BootstrapOwner(
            UserRepository userRepository,
            ActivityLogRepository activityLogRepository,
            TransactionTemplate transactionTemplate,
            Clock clock,
            @Value("${lfae.bootstrap-owner-email}") String bootstrapOwnerEmail
    ) {
        this.userRepository = userRepository;
        this.activityLogRepository = activityLogRepository;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
        this.bootstrapOwnerEmail = bootstrapOwnerEmail;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRole(Role.OWNER)) {
            return;
        }

        // The email is never logged (logs end up in Cloud Run, and it's personal data): only the id
        if (bootstrapOwnerEmail.isBlank()) {
            log.warn("There is no owner and LFAE_BOOTSTRAP_OWNER_EMAIL is empty: nobody can add or manage dashboard users");
            return;
        }

        // Normalized like LoginService does, so the first login finds this user by email
        String email = bootstrapOwnerEmail.trim().toLowerCase(Locale.ROOT);
        String displayName = displayNameOf(email);

        // A TransactionTemplate rather than @Transactional, so a failed insert can be caught here:
        // the failed transaction is already rolled back when the exception reaches the catch
        try {
            transactionTemplate.executeWithoutResult(status -> createOrPromote(email, displayName));
        } catch (DataIntegrityViolationException e) {
            // Two instances started together on an empty database: the other one won the race
            if (!userRepository.existsByRole(Role.OWNER)) {
                throw e;
            }
            log.info("Another instance created the first owner at the same time");
        }
    }

    /**
     * The part before the @, as the display name (Google gives us no name; editable later). An invalid
     * or too long value is a configuration mistake: the API refuses to start so it's seen at once.
     */
    private static String displayNameOf(String email) {
        int at = email.indexOf('@');
        boolean valid = at > 0
                && at == email.lastIndexOf('@')
                && at < email.length() - 1
                && email.length() <= MAX_EMAIL_LENGTH
                && at <= MAX_DISPLAY_NAME_LENGTH;
        if (!valid) {
            throw new IllegalStateException("LFAE_BOOTSTRAP_OWNER_EMAIL is not a valid email, or it is too long");
        }
        return email.substring(0, at);
    }

    private void createOrPromote(String email, String displayName) {
        // One instant for every row written here
        Instant now = Instant.now(clock);
        Optional<User> existing = userRepository.findByEmail(email);

        if (existing.isEmpty()) {
            // createdBy and the log line's actor are null: the system did it. saveAndFlush so a
            // duplicate email fails inside the transaction, where run() can catch it
            User owner = userRepository.saveAndFlush(new User(email, displayName, Role.OWNER, null, now));
            activityLogRepository.save(ActivityLog.userCreated(null, owner.getId(), displayName, now));
            log.info("Created the first owner (user {})", owner.getId());
            return;
        }

        // E.g. a backup restored without any owner: promote that user instead of creating a second one
        User user = existing.get();
        user.setRole(Role.OWNER);
        activityLogRepository.save(ActivityLog.roleChanged(null, user.getId(), user.getDisplayName(), now));
        if (!user.isActive()) {
            user.setActive(true);
            activityLogRepository.save(ActivityLog.userActivated(null, user.getId(), user.getDisplayName(), now));
        }
        // An edit by the system, unlike a login: updated_* says who last changed the user
        user.setUpdatedAt(now);
        user.setUpdatedBy(null);
        log.info("Made an existing user the first owner (user {})", user.getId());
    }
}
