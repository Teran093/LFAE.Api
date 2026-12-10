package com.lfae.api.services;

import com.lfae.api.exceptions.ConflictException;
import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.CreateUserRequest;
import com.lfae.api.models.dto.MeResponse;
import com.lfae.api.models.dto.UserResponse;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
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
    private final Clock clock;

    public UserService(
            UserRepository userRepository,
            ActivityLogRepository activityLogRepository,
            UserSessionService userSessionService,
            Clock clock) {
        this.userRepository = userRepository;
        this.activityLogRepository = activityLogRepository;
        this.userSessionService = userSessionService;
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
     * Signs the user out everywhere. The log line goes first: endAllSessions commits on its own at once,
     * so if saving the line failed afterwards, the sessions would be gone with no record of it.
     */
    @Transactional
    public void revokeAllSessions(UUID userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
        activityLogRepository.save(ActivityLog.sessionsRevoked(userId, userId, user.getDisplayName(), clock.instant()));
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
        User user = new User(request.email(), request.displayName().trim(), request.role(), actorId, now);
        if (userRepository.existsByEmail(user.getEmail())) {
            throw new ConflictException("A user with this email already exists", "USER_EMAIL_TAKEN");
        }

        userRepository.save(user);
        activityLogRepository.save(ActivityLog.userCreated(actorId, user.getId(), user.getDisplayName(), now));
        return toResponse(user);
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
