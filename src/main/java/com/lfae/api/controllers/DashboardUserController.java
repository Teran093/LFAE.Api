package com.lfae.api.controllers;

import com.lfae.api.models.dto.CreateUserRequest;
import com.lfae.api.models.dto.UpdateUserRequest;
import com.lfae.api.models.dto.UserResponse;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** Managing dashboard users, owners only (rules in SecurityConfig). */
@RestController
@RequestMapping("/api/dashboard/users")
public class DashboardUserController {
    private final UserService userService;

    public DashboardUserController(UserService userService) {
        this.userService = userService;
    }

    /** All users, no paging: the team is small. */
    @GetMapping
    public List<UserResponse> findAll() {
        return userService.findAll();
    }

    /** 404 if there is no such user; an id that isn't a UUID is a 400 before reaching here. */
    @GetMapping("/{id}")
    public UserResponse findById(@PathVariable UUID id) {
        return userService.findById(id);
    }

    /** 201 with Location pointing to the new user. The signed-in owner is recorded as who added them. */
    @PostMapping
    public ResponseEntity<UserResponse> create(
            @AuthenticationPrincipal LfaeUser currentUser,
            @Valid @RequestBody CreateUserRequest request
    ) {
        UserResponse created = userService.create(currentUser.id(), request);
        return ResponseEntity.created(URI.create("/api/dashboard/users/" + created.id())).body(created);
    }

    /** Changes any of name, email, role and active; answers the user as it is afterwards. */
    @PatchMapping("/{id}")
    public UserResponse update(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRequest request
    ) {
        return userService.update(currentUser.id(), id, request);
    }

    /**
     * Signs the user out on every device; they stay active and can sign in again. Allowed on oneself,
     * but unlike /api/me/sessions/revoke it leaves this browser's dead cookie in place.
     */
    @PostMapping("/{id}/sessions/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeAllSessions(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id) {
        userService.revokeAllSessions(currentUser.id(), id);
    }

    /** Unlinks the user's Google account and ends their sessions; 204 also if it wasn't linked. */
    @PostMapping("/{id}/google/unlink")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlinkGoogle(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id) {
        userService.unlinkGoogle(currentUser.id(), id);
    }
}
