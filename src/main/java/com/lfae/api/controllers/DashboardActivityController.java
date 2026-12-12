package com.lfae.api.controllers;

import com.lfae.api.models.dto.ActivityLogResponse;
import com.lfae.api.models.dto.PageResponse;
import com.lfae.api.models.entities.ActivityAction;
import com.lfae.api.services.ActivityLogService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/** The dashboard's Activity page, owners only (rule in SecurityConfig). */
@RestController
@RequestMapping("/api/dashboard/activity")
public class DashboardActivityController {
    private final ActivityLogService activityLogService;

    public DashboardActivityController(ActivityLogService activityLogService) {
        this.activityLogService = activityLogService;
    }

    /**
     * Newest first, every filter optional. from and to are ISO instants (2026-12-01T00:00:00Z); action
     * is lowercase (role_change). A bad value, page below 0 or size outside 1–100 is a 400.
     */
    @GetMapping
    public PageResponse<ActivityLogResponse> find(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) ActivityAction action,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size
    ) {
        return activityLogService.find(userId, targetType, action, from, to, page, size);
    }
}
