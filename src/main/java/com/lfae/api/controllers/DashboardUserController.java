package com.lfae.api.controllers;

import com.lfae.api.models.dto.UserResponse;
import com.lfae.api.services.UserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Managing dashboard users, owners only (rules in SecurityConfig). Writes join it in parts 6.4–6.6. */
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
}
