package com.lfae.api.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import java.time.Duration;

/**
 * Keeps Google's login request (its state) in the session like Spring does, but a session created
 * just for it lives 10 minutes instead of 8 hours, so abandoned logins don't pile up in spring_session.
 * SecurityConfig's success handler gives the session its 8 hours back.
 */
public class ShortLivedAuthorizationRequestRepository implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {
    private static final Duration PRE_LOGIN_TIMEOUT = Duration.ofMinutes(10);

    // Spring's class is final, so this wraps it instead of extending it
    private final HttpSessionOAuth2AuthorizationRequestRepository delegate =
            new HttpSessionOAuth2AuthorizationRequestRepository();

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return delegate.loadAuthorizationRequest(request);
    }

    @Override
    public void saveAuthorizationRequest(
            OAuth2AuthorizationRequest authorizationRequest,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        delegate.saveAuthorizationRequest(authorizationRequest, request, response);

        // Only a session this request created: a signed-in user who starts a login and gives up
        // keeps their 8 hours
        HttpSession session = request.getSession(false);
        if (authorizationRequest != null && session != null && session.isNew()) {
            session.setMaxInactiveInterval((int) PRE_LOGIN_TIMEOUT.toSeconds());
        }
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        return delegate.removeAuthorizationRequest(request, response);
    }
}
