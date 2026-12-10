package com.lfae.api.security;

import com.lfae.api.models.entities.LoginRejectionReason;
import com.lfae.api.models.entities.Role;
import com.lfae.api.services.LoginResult;
import com.lfae.api.services.LoginService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** How Google's ID token reaches LoginService, and how its answer becomes a session user or an error. */
@ExtendWith(MockitoExtension.class)
class LfaeOidcUserServiceTest {

    @Mock
    private LoginService loginService;

    @InjectMocks
    private LfaeOidcUserService service;

    @Test
    void acceptedLoginBecomesAnLfaeUserWithNothingFromGoogle() {
        UUID id = UUID.randomUUID();
        when(loginService.login("sub-1", "ana@example.com", true)).thenReturn(new LoginResult.Accepted(id, Role.OWNER));

        OidcUser user = service.loadUser(request(true));

        assertThat(user).isEqualTo(new LfaeUser(id, Role.OWNER));
        assertThat(user.getName()).isEqualTo(id.toString());
        assertThat(user.getClaims()).isEmpty();
    }

    @Test
    void rejectedLoginOnlySaysNoAccess() {
        when(loginService.login("sub-1", "ana@example.com", true))
                .thenReturn(new LoginResult.Rejected(LoginRejectionReason.NOT_REGISTERED));

        // The reason stays in the activity log: the browser only learns "no_access"
        assertThatThrownBy(() -> service.loadUser(request(true)))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo(LfaeOidcUserService.NO_ACCESS));
    }

    @Test
    void missingEmailVerifiedClaimCountsAsUnverified() {
        when(loginService.login("sub-1", "ana@example.com", false))
                .thenReturn(new LoginResult.Rejected(LoginRejectionReason.EMAIL_UNVERIFIED));

        assertThatThrownBy(() -> service.loadUser(request(null))).isInstanceOf(OAuth2AuthenticationException.class);
        verify(loginService).login("sub-1", "ana@example.com", false);
    }

    @Test
    void databaseErrorBecomesAnAuthenticationError() {
        when(loginService.login("sub-1", "ana@example.com", true))
                .thenThrow(new DataAccessResourceFailureException("database down"));

        // An AuthenticationException, so Spring sends the browser to ?error=failed instead of a 500
        assertThatThrownBy(() -> service.loadUser(request(true)))
                .isInstanceOf(InternalAuthenticationServiceException.class)
                .hasCauseInstanceOf(DataAccessResourceFailureException.class);
    }

    // What Spring hands over after checking Google's answer: only the ID token's claims matter here
    private static OidcUserRequest request(Boolean emailVerified) {
        Instant now = Instant.now();
        OidcIdToken.Builder idToken = OidcIdToken.withTokenValue("id-token")
                .subject("sub-1")
                .claim("email", "ana@example.com")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60));
        if (emailVerified != null) {
            idToken.claim("email_verified", emailVerified);
        }
        return new OidcUserRequest(
                CommonOAuth2Provider.GOOGLE.getBuilder("google").clientId("test-client-id").clientSecret("secret").build(),
                new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access-token", now, now.plusSeconds(60)),
                idToken.build());
    }
}
