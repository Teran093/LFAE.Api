package com.lfae.api.services;

import com.lfae.api.models.dto.ActivityLogResponse;
import com.lfae.api.models.dto.PageResponse;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.models.entities.ActivityLog;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Reads the activity log for owners. The log is only written through ActivityLog's factories. */
@Service
@Transactional(readOnly = true)
public class ActivityLogService {
    // Newest first; the id breaks ties between lines of the same instant, so pages never overlap
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"));

    private final ActivityLogRepository activityLogRepository;
    private final UserRepository userRepository;

    public ActivityLogService(ActivityLogRepository activityLogRepository, UserRepository userRepository) {
        this.activityLogRepository = activityLogRepository;
        this.userRepository = userRepository;
    }

    /**
     * One page of lines; every filter is optional (null = not filtered). from is included, to is not.
     * Two queries for the page (the lines and the total), plus one for the names of who did them.
     */
    public PageResponse<ActivityLogResponse> find(
            UUID userId, String targetType, ActivityAction action, Instant from, Instant to, int page, int size
    ) {
        Specification<ActivityLog> filters = Specification.<ActivityLog>unrestricted()
                .and(equalTo("userId", userId))
                .and(equalTo("targetType", targetType))
                .and(equalTo("action", action))
                .and(from == null ? Specification.unrestricted()
                        : (line, query, cb) -> cb.greaterThanOrEqualTo(line.get("occurredAt"), from))
                .and(to == null ? Specification.unrestricted()
                        : (line, query, cb) -> cb.lessThan(line.get("occurredAt"), to));

        Page<ActivityLog> lines = activityLogRepository.findAll(filters, PageRequest.of(page, size, NEWEST_FIRST));

        // The current names of who did them, in one query instead of a join per line
        Set<UUID> userIds = lines.getContent().stream()
                .map(ActivityLog::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> names = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getDisplayName));

        return PageResponse.of(lines, line -> toResponse(line, names));
    }

    // A filter that wasn't sent adds no condition. Not null: Spring Data 4's and() refuses it
    private static Specification<ActivityLog> equalTo(String field, Object value) {
        return value == null ? Specification.unrestricted() : (line, query, cb) -> cb.equal(line.get(field), value);
    }

    private static ActivityLogResponse toResponse(ActivityLog line, Map<UUID, String> names) {
        return new ActivityLogResponse(
                line.getId(),
                line.getOccurredAt(),
                line.getUserId(),
                line.getUserId() == null ? null : names.get(line.getUserId()),
                line.getAction(),
                line.getAttemptedEmail(),
                line.getReason(),
                line.getTargetType(),
                line.getTargetId(),
                line.getTargetName());
    }
}
