package com.lfae.api.services;

import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.CreateUserRequest;
import com.lfae.api.models.dto.UpdateUserRequest;
import com.lfae.api.models.dto.UserResponse;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

/**
 * UserService's rules against lfae_test: the unique email and Hibernate's flush before queries
 * only show up with a real database. Each test rolls back, so the AFTER_COMMIT listener never runs:
 * these tests check the event is published, and part 8.6 that the sessions really go.
 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class UserServiceTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private Clock clock;

    @Autowired
    private ApplicationEvents events;

    // Spring Session's deletes commit on their own: replaced so the tests can't touch real rows
    @MockitoBean
    private UserSessionService userSessionService;

    private User owner;
    private User editor;
    private Instant start;

    @BeforeEach
    void setUp() {
        start = clock.instant();
        owner = TestUsers.save(userRepository, clock, Role.OWNER);
        editor = TestUsers.save(userRepository, clock, Role.EDITOR);
    }

    // --- create ---

    @Test
    void createNormalizesTheEmailAndLogs() {
        UserResponse created = userService.create(owner.getId(),
                new CreateUserRequest("  Ana.Nueva@Example.COM ", "Ana", Role.CONTRIBUTOR));

        assertThat(created.email()).isEqualTo("ana.nueva@example.com");
        assertThat(created.active()).isTrue();
        assertThat(created.linkedToGoogle()).isFalse();
        assertThat(userRepository.findById(created.id()).orElseThrow().getCreatedBy()).isEqualTo(owner.getId());
        assertOnlyLine(created.id(), ActivityAction.CREATE, "Ana");
    }

    @Test
    void createRefusesATakenEmailWhateverItsCase() {
        String taken = " " + editor.getEmail().toUpperCase() + " ";

        assertConflict(() -> userService.create(owner.getId(), new CreateUserRequest(taken, "Copy", Role.EDITOR)),
                "USER_EMAIL_TAKEN");
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    // --- read ---

    @Test
    void findAllListsActiveUsersFirstThenByName() {
        User inactive = TestUsers.save(userRepository, clock, Role.CONTRIBUTOR);
        inactive.setDisplayName("Aaron");
        inactive.setActive(false);
        owner.setDisplayName("Zoe");
        editor.setDisplayName("Bea");
        userRepository.flush();

        assertThat(userService.findAll()).extracting(UserResponse::displayName)
                .containsExactly("Bea", "Zoe", "Aaron");
    }

    @Test
    void unknownUserIsNotFound() {
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> userService.findById(unknown)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> userService.update(owner.getId(), unknown, update(null, "X", null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> userService.unlinkGoogle(owner.getId(), unknown))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> userService.revokeAllSessions(owner.getId(), unknown))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // --- update: name and email ---

    @Test
    void renamingLogsAnUpdateWithTheNewName() {
        userService.update(owner.getId(), editor.getId(), update(null, "Edited name", null, null));

        User saved = reload(editor);
        assertThat(saved.getDisplayName()).isEqualTo("Edited name");
        assertThat(saved.getUpdatedBy()).isEqualTo(owner.getId());
        assertThat(saved.getUpdatedAt()).isAfterOrEqualTo(start);
        assertOnlyLine(editor.getId(), ActivityAction.UPDATE, "Edited name");
    }

    @Test
    void sendingTheSameValuesChangesAndLogsNothing() {
        Instant updatedAt = editor.getUpdatedAt();

        userService.update(owner.getId(), editor.getId(),
                update(editor.getEmail().toUpperCase(), editor.getDisplayName(), Role.EDITOR, true));

        assertThat(reload(editor).getUpdatedAt()).isEqualTo(updatedAt);
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    @Test
    void emailCanBeFixedBeforeTheFirstSignIn() {
        userService.update(owner.getId(), editor.getId(), update(" Fixed.Email@Example.com", null, null, null));

        assertThat(reload(editor).getEmail()).isEqualTo("fixed.email@example.com");
        assertOnlyLine(editor.getId(), ActivityAction.UPDATE, editor.getDisplayName());
    }

    @Test
    void emailOfAUserLinkedToGoogleCantChange() {
        linkToGoogle(editor);

        assertConflict(() -> userService.update(owner.getId(), editor.getId(), update("new@example.com", null, null, null)),
                "EMAIL_MANAGED_BY_GOOGLE");
    }

    @Test
    void emailTakenByAnotherUserIsAConflictNotAConstraintError() {
        // If the email were set before the check, Hibernate would flush it first and the unique
        // constraint would fail instead of our 409
        assertConflict(() -> userService.update(owner.getId(), editor.getId(), update(owner.getEmail(), "New name", null, null)),
                "USER_EMAIL_TAKEN");
        assertThat(activityLogRepository.findAll()).isEmpty();
    }

    // --- update: role ---

    @Test
    void roleChangeIsLoggedAndKeepsTheSessions() {
        userService.update(owner.getId(), editor.getId(), update(null, null, Role.CONTRIBUTOR, null));

        assertThat(reload(editor).getRole()).isEqualTo(Role.CONTRIBUTOR);
        assertOnlyLine(editor.getId(), ActivityAction.ROLE_CHANGE, editor.getDisplayName());
        assertThat(events.stream(UserAccessChanged.class)).isEmpty();
    }

    @Test
    void anEditorCanBecomeOwner() {
        userService.update(owner.getId(), editor.getId(), update(null, null, Role.OWNER, null));

        assertThat(reload(editor).getRole()).isEqualTo(Role.OWNER);
    }

    @Test
    void ownerRoleCantBeRemoved() {
        User otherOwner = TestUsers.save(userRepository, clock, Role.OWNER);

        assertConflict(() -> userService.update(owner.getId(), otherOwner.getId(), update(null, null, Role.EDITOR, null)),
                "OWNER_ROLE_IS_PERMANENT");
    }

    // --- update: active ---

    @Test
    void deactivatingLogsAndPublishesTheEvent() {
        userService.update(owner.getId(), editor.getId(), update(null, null, null, false));

        assertThat(reload(editor).isActive()).isFalse();
        assertOnlyLine(editor.getId(), ActivityAction.DEACTIVATE, editor.getDisplayName());
        assertThat(events.stream(UserAccessChanged.class)).containsExactly(new UserAccessChanged(editor.getId()));
    }

    @Test
    void nobodyCanDeactivateThemselves() {
        assertConflict(() -> userService.update(owner.getId(), owner.getId(), update(null, null, null, false)),
                "CANNOT_DEACTIVATE_SELF");
    }

    @Test
    void anOwnerCanBeDeactivatedWhileAnotherIsActive() {
        User otherOwner = TestUsers.save(userRepository, clock, Role.OWNER);

        userService.update(owner.getId(), otherOwner.getId(), update(null, null, null, false));

        assertThat(reload(otherOwner).isActive()).isFalse();
    }

    @Test
    void theLastActiveOwnerCantBeDeactivated() {
        // Only the role matters here; the API itself only lets owners call update
        assertConflict(() -> userService.update(editor.getId(), owner.getId(), update(null, null, null, false)),
                "LAST_ACTIVE_OWNER");
        assertThat(events.stream(UserAccessChanged.class)).isEmpty();
    }

    @Test
    void anInactiveOwnerDoesntCountAsAnotherOwner() {
        User inactiveOwner = TestUsers.save(userRepository, clock, Role.OWNER);
        inactiveOwner.setActive(false);
        userRepository.flush();

        assertConflict(() -> userService.update(editor.getId(), owner.getId(), update(null, null, null, false)),
                "LAST_ACTIVE_OWNER");
    }

    @Test
    void activatingIsLoggedWithoutEndingSessions() {
        editor.setActive(false);
        userRepository.flush();

        userService.update(owner.getId(), editor.getId(), update(null, null, null, true));

        assertThat(reload(editor).isActive()).isTrue();
        assertOnlyLine(editor.getId(), ActivityAction.ACTIVATE, editor.getDisplayName());
        assertThat(events.stream(UserAccessChanged.class)).isEmpty();
    }

    @Test
    void severalChangesLogOneLineEach() {
        userService.update(owner.getId(), editor.getId(), update(null, "Renamed", Role.CONTRIBUTOR, false));

        assertThat(linesAbout(editor.getId())).extracting(ActivityLog::getAction)
                .containsExactlyInAnyOrder(ActivityAction.UPDATE, ActivityAction.ROLE_CHANGE, ActivityAction.DEACTIVATE);
        // Every line carries the name as it is after the change
        assertThat(linesAbout(editor.getId())).extracting(ActivityLog::getTargetName).containsOnly("Renamed");
    }

    // --- unlink Google ---

    @Test
    void unlinkingGoogleClearsTheAccountLogsAndPublishesTheEvent() {
        linkToGoogle(editor);

        userService.unlinkGoogle(owner.getId(), editor.getId());

        assertThat(reload(editor).getGoogleSubject()).isNull();
        assertThat(reload(editor).getUpdatedBy()).isEqualTo(owner.getId());
        assertOnlyLine(editor.getId(), ActivityAction.GOOGLE_UNLINK, editor.getDisplayName());
        assertThat(events.stream(UserAccessChanged.class)).containsExactly(new UserAccessChanged(editor.getId()));
    }

    @Test
    void unlinkingAUserNotLinkedDoesNothing() {
        userService.unlinkGoogle(owner.getId(), editor.getId());

        assertThat(activityLogRepository.findAll()).isEmpty();
        assertThat(events.stream(UserAccessChanged.class)).isEmpty();
    }

    // --- sessions ---

    @Test
    void revokingSessionsLogsAndEndsThem() {
        userService.revokeAllSessions(owner.getId(), editor.getId());

        assertOnlyLine(editor.getId(), ActivityAction.SESSIONS_REVOKE, editor.getDisplayName());
        verify(userSessionService).endAllSessions(editor.getId());
    }

    // --- helpers ---

    private static UpdateUserRequest update(String email, String displayName, Role role, Boolean active) {
        return new UpdateUserRequest(email, displayName, role, active);
    }

    private User reload(User user) {
        userRepository.flush();
        return userRepository.findById(user.getId()).orElseThrow();
    }

    private void linkToGoogle(User user) {
        user.setGoogleSubject("google-" + UUID.randomUUID());
        userRepository.flush();
    }

    private List<ActivityLog> linesAbout(UUID userId) {
        return activityLogRepository.findAll().stream()
                .filter(line -> userId.toString().equals(line.getTargetId()))
                .toList();
    }

    // Exactly one line in the whole log: this action, by the owner, about that user, with that name
    private void assertOnlyLine(UUID targetId, ActivityAction action, String targetName) {
        assertThat(activityLogRepository.findAll()).singleElement().satisfies(line -> {
            assertThat(line.getAction()).isEqualTo(action);
            assertThat(line.getUserId()).isEqualTo(owner.getId());
            assertThat(line.getTargetType()).isEqualTo("user");
            assertThat(line.getTargetId()).isEqualTo(targetId.toString());
            assertThat(line.getTargetName()).isEqualTo(targetName);
        });
    }

    private static void assertConflict(Runnable call, String code) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ConflictException.class)
                .extracting(e -> ((ConflictException) e).getErrorCode())
                .isEqualTo(code);
    }
}
