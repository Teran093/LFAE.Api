package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.MeResponse;
import com.lfae.api.models.dto.UserResponse;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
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
