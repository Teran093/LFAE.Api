package com.lfae.api.security;

import com.lfae.api.models.entities.Role;
import com.lfae.api.services.LoginResult;
import com.lfae.api.services.LoginService;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Runs after Google confirms who someone is: applies our login rules and returns the user the session
 * stores. Not transactional on purpose, so a rejection is thrown after LoginService has committed its
 * activity log line.
 */
@Service
public class LfaeOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {
    /** The only error code a refused login carries; the reason stays in the activity log. */
    public static final String NO_ACCESS = "no_access";
    private final LoginService loginService;

    public LfaeOidcUserService(LoginService loginService) {
        this.loginService = loginService;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        // Spring has already verified this token, so its claims need no extra call to Google
        OidcIdToken token = userRequest.getIdToken();
        String googleSubject = token.getSubject();
        String email = token.getEmail();
        // The claim can be missing (null): treat that as unverified instead of failing
        boolean emailVerified = Boolean.TRUE.equals(token.getEmailVerified());

        LoginResult result;
        try {
            result = loginService.login(googleSubject, email, emailVerified);
        } catch (RuntimeException e) {
            // Spring only sends AuthenticationExceptions to the failure handler: without this, a
            // database error showed a raw 500 instead of ending on ?error=failed
            throw new InternalAuthenticationServiceException("The login rules could not be applied", e);
        }

        return switch (result) {
            case LoginResult.Accepted(UUID userId, Role role) -> new LfaeUser(userId, role);
            case LoginResult.Rejected r -> throw new OAuth2AuthenticationException(new OAuth2Error(NO_ACCESS));
        };
    }
}
