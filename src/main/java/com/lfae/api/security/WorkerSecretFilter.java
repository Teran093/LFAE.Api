package com.lfae.api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Only the Cloudflare Worker may call the API in production: it adds a header with a shared
 * secret, and any request without it gets a 403. Runs before everything else, so a bot calling
 * Cloud Run's address directly never reads a session or the database (which would wake Neon up).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class WorkerSecretFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-LFAE-Worker-Secret";
    private static final int MIN_SECRET_LENGTH = 32;
    // The weekly GitHub Action calls Cloud Run directly, with its own token (InternalController)
    private static final String HOUSEKEEPING_URI = "/api/internal/housekeeping";

    // Empty when LFAE_WORKER_SECRET isn't set (local development): the filter then lets all through
    private final byte[] secret;

    public WorkerSecretFilter(@Value("${lfae.worker-secret}") String workerSecret) {
        String trimmed = workerSecret.trim();
        // Fail at startup rather than run with a secret short enough to guess
        if (!trimmed.isEmpty() && trimmed.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException("LFAE_WORKER_SECRET must be at least " + MIN_SECRET_LENGTH + " characters");
        }
        this.secret = trimmed.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (secret.length == 0) {
            return true;
        }
        boolean isHousekeeping = "POST".equals(request.getMethod())
                && HOUSEKEEPING_URI.equals(request.getRequestURI());
        return isHousekeeping;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!hasSecret(request.getHeader(HEADER))) {
            // No body: whoever calls without the secret isn't our client
            response.setStatus(HttpStatus.FORBIDDEN.value());
            return;
        }
        filterChain.doFilter(request, response);
    }

    // MessageDigest.isEqual takes as long whichever character differs, so timing can't reveal the
    // secret bit by bit
    private boolean hasSecret(String received) {
        if (received == null) {
            return false;
        }
        return MessageDigest.isEqual(secret, received.getBytes(StandardCharsets.UTF_8));
    }
}
