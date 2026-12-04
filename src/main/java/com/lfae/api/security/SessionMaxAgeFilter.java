package com.lfae.api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Ends sessions started more than 30 days ago, however active they are: Spring Session only has
 * the idle timeout (8 hours). Not a bean, or Spring Boot would also run it outside the security chain.
 */
public class SessionMaxAgeFilter extends OncePerRequestFilter {
    private static final Duration MAX_AGE = Duration.ofDays(30);

    private final Clock clock;

    public SessionMaxAgeFilter(Clock clock) {
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        // false: never create a session for a request that doesn't bring one
        HttpSession session = request.getSession(false);

        if (session != null) {
            // Kept when signing in changes the session id, so it counts from the start of the login
            Instant createdAt = Instant.ofEpochMilli(session.getCreationTime());
            if (createdAt.plus(MAX_AGE).isBefore(Instant.now(clock))) {
                session.invalidate();
            }
        }

        // Always continue: without a session, protected routes answer 401 on their own
        filterChain.doFilter(request, response);
    }
}
