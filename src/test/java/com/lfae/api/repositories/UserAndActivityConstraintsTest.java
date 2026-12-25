package com.lfae.api.repositories;

import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The V3 constraints, the last line of defence if the API ever gets a rule wrong. Rows go in with
 * plain SQL, so the entities' own checks (lowercase email…) can't hide a missing constraint.
 * Against lfae_test; each test rolls back. One violation per test: PostgreSQL refuses anything
 * else in a transaction after an error.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserAndActivityConstraintsTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private UserRepository userRepository;

    // --- users ---

    @Test
    void aValidUserIsAccepted() {
        UUID id = insertUser("valid@example.com", null, "Valid", "editor");

        assertThat(userRepository.findById(id)).isPresent();
    }

    @Test
    void emailMustBeLowercase() {
        assertViolates(() -> insertUser("Upper@Example.com", null, "Upper", "editor"), "chk_users_email_lowercase");
    }

    @Test
    void emailIsUnique() {
        insertUser("same@example.com", null, "First", "editor");

        assertViolates(() -> insertUser("same@example.com", null, "Second", "editor"), "uq_users_email");
    }

    @Test
    void aGoogleAccountLinksToOneUserOnly() {
        insertUser("first@example.com", "sub-1", "First", "editor");

        assertViolates(() -> insertUser("second@example.com", "sub-1", "Second", "editor"), "uq_users_google_subject");
    }

    @Test
    void manyUsersCanBeUnlinked() {
        insertUser("first@example.com", null, "First", "editor");
        insertUser("second@example.com", null, "Second", "editor");

        assertThat(userRepository.count()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void displayNameCantBeBlank() {
        assertViolates(() -> insertUser("blank@example.com", null, "   ", "editor"), "chk_users_display_name_not_empty");
    }

    @Test
    void roleMustBeKnownAndLowercase() {
        assertViolates(() -> insertUser("admin@example.com", null, "Admin", "admin"), "chk_users_role");
    }

    @Test
    void roleIsStoredLowercase() {
        assertViolates(() -> insertUser("caps@example.com", null, "Caps", "OWNER"), "chk_users_role");
    }

    @Test
    void createdByMustBeAUser() {
        assertViolates(() -> jdbcClient.sql("""
                        INSERT INTO users (email, display_name, role, created_at, created_by, updated_at)
                        VALUES ('orphan@example.com', 'Orphan', 'editor', now(), :createdBy, now())""")
                .param("createdBy", UUID.randomUUID())
                .update(), "fk_users_created_by");
    }

    // --- activity_log ---

    @Test
    void validLinesAreAccepted() {
        UUID userId = insertUser("actor@example.com", null, "Actor", "owner");

        insertLine(userId, "login", null, null, null, null, null);
        insertLine(null, "login_rejected", "not_registered", "someone@example.com", null, null, null);
        insertLine(userId, "update", null, null, "user", userId.toString(), "Actor");
        insertLine(userId, "default_change", null, null, "language", "es", "Spanish");

        assertThat(jdbcClient.sql("SELECT count(*) FROM activity_log").query(Long.class).single()).isEqualTo(4);
    }

    @Test
    void actionMustBeKnown() {
        assertViolates(() -> insertLine(null, "hack", null, null, null, null, null), "chk_activity_action");
    }

    @Test
    void aRejectedLoginNeedsAKnownReason() {
        assertViolates(() -> insertLine(null, "login_rejected", null, "x@example.com", null, null, null),
                "chk_activity_reason");
    }

    @Test
    void onlyRejectedLoginsHaveAReason() {
        assertViolates(() -> insertLine(null, "login", "deactivated", null, null, null, null), "chk_activity_reason");
    }

    @Test
    void onlyRejectedLoginsKeepAnEmail() {
        assertViolates(() -> insertLine(null, "logout", null, "x@example.com", null, null, null),
                "chk_activity_attempted_email");
    }

    @Test
    void aTargetIsAllThreeColumnsOrNone() {
        assertViolates(() -> insertLine(null, "update", null, null, "user", UUID.randomUUID().toString(), null),
                "chk_activity_target");
    }

    @Test
    void theActorMustBeAUser() {
        assertViolates(() -> insertLine(UUID.randomUUID(), "login", null, null, null, null, null), "fk_activity_user");
    }

    // --- repository queries the rules rely on ---

    @Test
    void activeOwnersExcludeInactiveOnesAndOtherRoles() {
        UUID active = insertUser("active-owner@example.com", null, "Active", "owner");
        insertUser("editor@example.com", null, "Editor", "editor");
        UUID inactive = insertUser("inactive-owner@example.com", null, "Inactive", "owner");
        jdbcClient.sql("UPDATE users SET active = false WHERE id = :id").param("id", inactive).update();

        assertThat(userRepository.findByRoleAndActiveTrue(Role.OWNER)).extracting(User::getId).containsExactly(active);
    }

    @Test
    void lookupsByEmailAndGoogleAccount() {
        UUID id = insertUser("lookup@example.com", "sub-lookup", "Lookup", "editor");

        assertThat(userRepository.findByEmail("lookup@example.com")).map(User::getId).contains(id);
        assertThat(userRepository.existsByEmail("lookup@example.com")).isTrue();
        assertThat(userRepository.existsByEmail("other@example.com")).isFalse();
        assertThat(userRepository.findByGoogleSubject("sub-lookup")).map(User::getId).contains(id);
        assertThat(userRepository.existsByRole(Role.EDITOR)).isTrue();
    }

    // --- helpers ---

    private UUID insertUser(String email, String googleSubject, String displayName, String role) {
        return jdbcClient.sql("""
                        INSERT INTO users (email, google_subject, display_name, role, created_at, updated_at)
                        VALUES (:email, :sub, :name, :role, now(), now())
                        RETURNING id""")
                .param("email", email)
                .param("sub", googleSubject)
                .param("name", displayName)
                .param("role", role)
                .query(UUID.class)
                .single();
    }

    private void insertLine(UUID userId, String action, String reason, String attemptedEmail,
                            String targetType, String targetId, String targetName) {
        jdbcClient.sql("""
                        INSERT INTO activity_log (occurred_at, user_id, action, reason, attempted_email,
                                                  target_type, target_id, target_name)
                        VALUES (:at, :userId, :action, :reason, :email, :type, :targetId, :name)""")
                .param("at", Timestamp.from(Instant.now()))
                .param("userId", userId)
                .param("action", action)
                .param("reason", reason)
                .param("email", attemptedEmail)
                .param("type", targetType)
                .param("targetId", targetId)
                .param("name", targetName)
                .update();
    }

    // The message names the constraint (logServerErrorDetail=false only hides the values)
    private static void assertViolates(Runnable insert, String constraint) {
        assertThatThrownBy(insert::run)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }
}
