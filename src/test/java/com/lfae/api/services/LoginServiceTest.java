package com.lfae.api.services;

import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.LoginRejectionReason;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The rules that decide whether a Google account may sign in, one test per case, with made-up
 * Google claims (Google is never called). Against lfae_test; each test rolls back.
 */
@SpringBootTest
@Transactional
class LoginServiceTest {

    @Autowired
    private LoginService loginService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private Clock clock;

    // Added by an owner, never signed in: no Google account linked yet
    private User user;
    private Instant start;

    @BeforeEach
    void setUp() {
        start = clock.instant();
        user = TestUsers.save(userRepository, clock, Role.EDITOR);
    }

    // --- first sign-in: linked by email ---

    @Test
    void firstSignInLinksTheAccountByVerifiedEmail() {
        LoginResult result = loginService.login("sub-new", user.getEmail(), true);

        assertThat(result).isEqualTo(new LoginResult.Accepted(user.getId(), Role.EDITOR));
        User saved = reload(user);
        assertThat(saved.getGoogleSubject()).isEqualTo("sub-new");
        assertThat(saved.getLastLoginAt()).isAfterOrEqualTo(start);
        assertOnlyLoginLine(user.getId());
    }

    @Test
    void emailCaseAndSpacesFromGoogleDontMatter() {
        LoginResult result = loginService.login("sub-new", "  " + user.getEmail().toUpperCase() + " ", true);

        assertThat(result).isInstanceOf(LoginResult.Accepted.class);
        assertThat(reload(user).getGoogleSubject()).isEqualTo("sub-new");
    }

    @Test
    void unverifiedEmailCantLinkAnAccount() {
        assertRejected(loginService.login("sub-new", user.getEmail(), false),
                LoginRejectionReason.EMAIL_UNVERIFIED, user.getEmail());
        assertThat(reload(user).getGoogleSubject()).isNull();
    }

    @Test
    void missingEmailIsTreatedAsUnverified() {
        assertRejected(loginService.login("sub-new", null, true), LoginRejectionReason.EMAIL_UNVERIFIED, null);
    }

    @Test
    void unknownEmailIsNotRegistered() {
        assertRejected(loginService.login("sub-new", "Stranger@Example.com", true),
                LoginRejectionReason.NOT_REGISTERED, "stranger@example.com");
    }

    @Test
    void emailLinkedToAnotherGoogleAccountIsAMismatch() {
        user.setGoogleSubject("sub-original");
        userRepository.flush();

        assertRejected(loginService.login("sub-other", user.getEmail(), true),
                LoginRejectionReason.ACCOUNT_MISMATCH, user.getEmail());
        assertThat(reload(user).getGoogleSubject()).isEqualTo("sub-original");
    }

    @Test
    void deactivatedUserIsNotLinked() {
        user.setActive(false);
        userRepository.flush();

        assertRejected(loginService.login("sub-new", user.getEmail(), true),
                LoginRejectionReason.DEACTIVATED, user.getEmail());
        assertThat(reload(user).getGoogleSubject()).isNull();
    }

    // --- later sign-ins: matched by sub ---

    @Test
    void laterSignInsAreMatchedBySub() {
        user.setGoogleSubject("sub-1");
        userRepository.flush();

        // Even an unverified email: the sub alone identifies the account once linked
        LoginResult result = loginService.login("sub-1", user.getEmail(), false);

        assertThat(result).isEqualTo(new LoginResult.Accepted(user.getId(), Role.EDITOR));
        assertOnlyLoginLine(user.getId());
    }

    @Test
    void deactivatedUserMatchedBySubIsRejected() {
        user.setGoogleSubject("sub-1");
        user.setActive(false);
        userRepository.flush();

        assertRejected(loginService.login("sub-1", user.getEmail(), true),
                LoginRejectionReason.DEACTIVATED, user.getEmail());
        assertThat(reload(user).getLastLoginAt()).isNull();
    }

    @Test
    void emailChangedAtGoogleIsFollowed() {
        user.setGoogleSubject("sub-1");
        userRepository.flush();

        loginService.login("sub-1", "New.Address@Example.com", true);

        assertThat(reload(user).getEmail()).isEqualTo("new.address@example.com");
    }

    @Test
    void unverifiedNewEmailIsNotFollowed() {
        String email = user.getEmail();
        user.setGoogleSubject("sub-1");
        userRepository.flush();

        LoginResult result = loginService.login("sub-1", "new.address@example.com", false);

        assertThat(result).isInstanceOf(LoginResult.Accepted.class);
        assertThat(reload(user).getEmail()).isEqualTo(email);
    }

    @Test
    void newEmailTakenByAnotherUserIsNotFollowed() {
        String email = user.getEmail();
        User other = TestUsers.save(userRepository, clock, Role.CONTRIBUTOR);
        user.setGoogleSubject("sub-1");
        userRepository.flush();

        LoginResult result = loginService.login("sub-1", other.getEmail(), true);

        // Still signed in, with the old email: the unique constraint is never reached
        assertThat(result).isInstanceOf(LoginResult.Accepted.class);
        assertThat(reload(user).getEmail()).isEqualTo(email);
    }

    @Test
    void theRoleComesFromUsers() {
        user.setGoogleSubject("sub-1");
        user.setRole(Role.OWNER);
        userRepository.flush();

        assertThat(loginService.login("sub-1", user.getEmail(), true))
                .isEqualTo(new LoginResult.Accepted(user.getId(), Role.OWNER));
    }

    // --- helpers ---

    private User reload(User saved) {
        userRepository.flush();
        return userRepository.findById(saved.getId()).orElseThrow();
    }

    private void assertOnlyLoginLine(UUID userId) {
        assertThat(activityLogRepository.findAll()).singleElement().satisfies(line -> {
            assertThat(line.getAction()).isEqualTo(ActivityAction.LOGIN);
            assertThat(line.getUserId()).isEqualTo(userId);
            assertThat(line.getAttemptedEmail()).isNull();
            assertThat(line.getReason()).isNull();
        });
    }

    // A refused sign-in has no user: only the email tried (normalized) and why
    private void assertRejected(LoginResult result, LoginRejectionReason reason, String attemptedEmail) {
        assertThat(result).isEqualTo(new LoginResult.Rejected(reason));
        ActivityLog line = activityLogRepository.findAll().getFirst();
        assertThat(activityLogRepository.count()).isEqualTo(1);
        assertThat(line.getAction()).isEqualTo(ActivityAction.LOGIN_REJECTED);
        assertThat(line.getReason()).isEqualTo(reason);
        assertThat(line.getAttemptedEmail()).isEqualTo(attemptedEmail);
        assertThat(line.getUserId()).isNull();
    }
}
