package com.lfae.api.controllers;

import com.lfae.api.models.dto.HousekeepingResult;
import com.lfae.api.services.HousekeepingService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Endpoints called by machines, not people: no session and no CSRF (SecurityConfig permits them).
 * Each one checks its own token instead.
 */
@RestController
@RequestMapping("/api/internal")
public class InternalController {
    private static final int MIN_TOKEN_LENGTH = 32;
    private static final String BEARER = "Bearer ";

    private final HousekeepingService housekeepingService;
    // Empty when LFAE_HOUSEKEEPING_TOKEN isn't set: the endpoint is then switched off
    private final byte[] housekeepingToken;

    public InternalController(
            HousekeepingService housekeepingService,
            @Value("${lfae.housekeeping-token}") String housekeepingToken
    ) {
        String token = housekeepingToken.trim();
        // Fail at startup rather than run with a token short enough to guess
        if (!token.isEmpty() && token.length() < MIN_TOKEN_LENGTH) {
            throw new IllegalStateException("LFAE_HOUSEKEEPING_TOKEN must be at least " + MIN_TOKEN_LENGTH + " characters");
        }
        this.housekeepingService = housekeepingService;
        this.housekeepingToken = token.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * The weekly clean-up, with Authorization: Bearer <token>. No token configured → 404, as if it
     * didn't exist; missing or wrong token → 401.
     */
    @PostMapping("/housekeeping")
    public HousekeepingResult housekeeping(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        if (housekeepingToken.length == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (!hasToken(authorization)) {
            // An AuthenticationException, so GlobalExceptionHandler answers the usual 401
            throw new BadCredentialsException("Missing or wrong housekeeping token");
        }
        return housekeepingService.run();
    }

    // MessageDigest.isEqual takes as long whichever character differs, so timing can't reveal the
    // token bit by bit, as an early-exit String.equals could
    private boolean hasToken(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER)) {
            return false;
        }
        byte[] received = authorization.substring(BEARER.length()).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(housekeepingToken, received);
    }
}
