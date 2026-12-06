package com.lfae.api.controllers;

import com.lfae.api.models.dto.MeResponse;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints about the signed-in user themselves, open to every role (each has its rule in SecurityConfig). */
@RestController
@RequestMapping("/api/me")
public class MeController {
    private final UserService userService;

    public MeController(UserService userService) {
        this.userService = userService;
    }

    /** Who is signed in. @AuthenticationPrincipal gives the LfaeUser that the session holds. */
    @GetMapping
    public MeResponse getMeResponse(@AuthenticationPrincipal LfaeUser currentUser) {
        return userService.findMe(currentUser.id());
    }
}
