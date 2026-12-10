package com.lfae.api.services;

import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.CreateUserRequest;
import com.lfae.api.models.dto.MeResponse;
import com.lfae.api.models.dto.UpdateUserRequest;
import com.lfae.api.models.dto.UserResponse;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Dashboard users for the API's endpoints: read-only unless a method says otherwise. */
@Service
@Transactional(readOnly = true)
public class UserService {
    private final UserRepository userRepository;
    private final ActivityLogRepository activityLogRepository;
    private final UserSessionService userSessionService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public UserService(
            UserRepository userRepository,
            ActivityLogRepository activityLogRepository,
            UserSessionService userSessionService,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.userRepository = userRepository;
        this.activityLogRepository = activityLogRepository;
        this.userSessionService = userSessionService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * The signed-in user, read from users rather than the session, whose copy only has the id and role.
     * Not found is rare: CurrentUserFilter already turns a deleted user's request into an anonymous one.
     */
    public MeResponse findMe(UUID userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
        return new MeResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole());
    }

    /**
     * Signs the user out everywhere; actorId is the user themselves or an owner. The log line goes
     * first: endAllSessions commits on its own at once, so if saving the line failed afterwards, the
     * sessions would be gone with no record of it. Nothing changes in users, so no event is needed.
     */
    @Transactional
    public void revokeAllSessions(UUID actorId, UUID userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
        activityLogRepository.save(ActivityLog.sessionsRevoked(actorId, userId, user.getDisplayName(), clock.instant()));
        userSessionService.endAllSessions(userId);
    }

    /** Every user for the dashboard's Users page: active first, then by name. */
    public List<UserResponse> findAll() {
        return userRepository.findAllByOrderByActiveDescDisplayNameAsc().stream()
                .map(UserService::toResponse)
                .toList();
    }

    /** One user, for the edit page. */
    public UserResponse findById(UUID id) {
        return toResponse(userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User", id)));
    }

    /**
     * Adds a user who can sign in with Google from now on. Checks the email after User has normalized
     * it, so "Ana@Example.com " counts as taken too. Two owners adding the same email at once still
     * hit the unique constraint: a 409 from GlobalExceptionHandler.
     */
    @Transactional
    public UserResponse create(UUID actorId, CreateUserRequest request) {
        Instant now = clock.instant();
        User user = new User(request.email(), request.displayName(), request.role(), actorId, now);
        if (userRepository.existsByEmail(user.getEmail())) {
            throw new ConflictException("A user with this email already exists", "USER_EMAIL_TAKEN");
        }

        userRepository.save(user);
        activityLogRepository.save(ActivityLog.userCreated(actorId, user.getId(), user.getDisplayName(), now));
        return toResponse(user);
    }

    /**
     * Applies a PATCH: only the fields sent, and only if they differ. Each rule failing is a 409 and
     * nothing is saved. A role change keeps the sessions (CurrentUserFilter applies it on the next
     * request); a deactivation ends them after the commit (UserAccessChanged).
     */
    @Transactional
    public UserResponse update(UUID actorId, UUID id, UpdateUserRequest request) {
        User user = userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User", id));
        boolean nameOrEmailChanged = false;

        if (request.displayName() != null && !request.displayName().equals(user.getDisplayName())) {
            user.setDisplayName(request.displayName());
            nameOrEmailChanged = true;
        }

        if (request.email() != null) {
            // Compared before setting it: a changed entity is flushed before existsByEmail runs, and
            // a taken email would then fail on the unique constraint instead of giving our 409
            String email = User.normalizeEmail(request.email());
            if (!email.equals(user.getEmail())) {
                if (user.getGoogleSubject() != null) {
                    throw new ConflictException("Once linked to Google, the email comes from Google", "EMAIL_MANAGED_BY_GOOGLE");
                }
                if (userRepository.existsByEmail(email)) {
                    throw new ConflictException("A user with this email already exists", "USER_EMAIL_TAKEN");
                }
                user.setEmail(email);
                nameOrEmailChanged = true;
            }
        }

        boolean roleChanged = request.role() != null && request.role() != user.getRole();
        if (roleChanged) {
            if (user.getRole() == Role.OWNER) {
                throw new ConflictException("The owner role can't be removed", "OWNER_ROLE_IS_PERMANENT");
            }
            user.setRole(request.role());
        }

        boolean deactivated = Boolean.FALSE.equals(request.active()) && user.isActive();
        boolean activated = Boolean.TRUE.equals(request.active()) && !user.isActive();
        if (deactivated) {
            if (id.equals(actorId)) {
                throw new ConflictException("You can't deactivate yourself", "CANNOT_DEACTIVATE_SELF");
            }
            if (user.getRole() == Role.OWNER) {
                ensureAnotherActiveOwner(id);
            }
            user.setActive(false);
        }
        if (activated) {
            user.setActive(true);
        }

        if (nameOrEmailChanged || roleChanged || deactivated || activated) {
            Instant now = clock.instant();
            user.setUpdatedAt(now);
            user.setUpdatedBy(actorId);
            // The name as it is after the change
            String name = user.getDisplayName();
            if (nameOrEmailChanged) {
                activityLogRepository.save(ActivityLog.userUpdated(actorId, id, name, now));
            }
            if (roleChanged) {
                activityLogRepository.save(ActivityLog.roleChanged(actorId, id, name, now));
            }
            if (deactivated) {
                activityLogRepository.save(ActivityLog.userDeactivated(actorId, id, name, now));
                eventPublisher.publishEvent(new UserAccessChanged(id));
            }
            if (activated) {
                activityLogRepository.save(ActivityLog.userActivated(actorId, id, name, now));
            }
        }
        // No save(): the user was read in this transaction, so Hibernate writes its changes on commit
        return toResponse(user);
    }

    /**
     * Unlinks the user's Google account, for someone who replaced it with a new one under the same
     * email: their next sign-in links the new one. Ends their sessions after the commit. Not linked
     * is already the result asked for, so it changes and logs nothing.
     */
    @Transactional
    public void unlinkGoogle(UUID actorId, UUID userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
        if (user.getGoogleSubject() == null) {
            return;
        }

        Instant now = clock.instant();
        user.setGoogleSubject(null);
        user.setUpdatedAt(now);
        user.setUpdatedBy(actorId);
        activityLogRepository.save(ActivityLog.googleUnlinked(actorId, userId, user.getDisplayName(), now));
        eventPublisher.publishEvent(new UserAccessChanged(userId));
    }

    /**
     * Refuses to leave the dashboard with no active owner. Locks the active owners' rows first, so two
     * owners deactivating each other at the same moment can't both pass: the second waits and counts one.
     */
    private void ensureAnotherActiveOwner(UUID ownerBeingDeactivated) {
        boolean anotherLeft = userRepository.findByRoleAndActiveTrue(Role.OWNER).stream()
                .anyMatch(owner -> !owner.getId().equals(ownerBeingDeactivated));
        if (!anotherLeft) {
            throw new ConflictException("At least one active owner must remain", "LAST_ACTIVE_OWNER");
        }
    }

    /** Says whether the user is linked to Google, never which account. */
    private static UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole(),
                user.isActive(),
                user.getGoogleSubject() != null,
                user.getLastLoginAt(),
                user.getCreatedAt());
    }
}
