package com.lfae.api.support;

import com.lfae.api.models.entities.User;
import com.lfae.api.security.LfaeUser;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Real Spring Session rows for a user, as if they had signed in with Google, for tests that need a
 * session in spring_session (not @WithLfaeUser's, which lives only in the test).
 */
public final class TestSessions {

    private TestSessions() {
    }

    /** Saves a signed-in session for the user and returns its id. */
    public static <S extends Session> String signIn(FindByIndexNameSessionRepository<S> repository, User user) {
        LfaeUser principal = new LfaeUser(user.getId(), user.getRole());
        S session = repository.createSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "google")));
        repository.save(session);
        return session.getId();
    }

    /** The SESSION cookie's value: Spring Session writes the id in Base64. */
    public static String cookieValue(String sessionId) {
        return Base64.getEncoder().encodeToString(sessionId.getBytes(StandardCharsets.UTF_8));
    }
}
