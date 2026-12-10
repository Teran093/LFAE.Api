package com.lfae.api.controllers;

import com.lfae.api.models.dto.MeResponse;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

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

    /**
     * Ends all of the user's sessions, this one too. Its row is already deleted by then; invalidate()
     * makes the response expire the browser's SESSION cookie.
     */
    @PostMapping("/sessions/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeAllSessions(@AuthenticationPrincipal LfaeUser currentUser, HttpServletRequest request) {
        userService.revokeAllSessions(currentUser.id(), currentUser.id());

        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }
}
