package com.lfae.api.config;

import com.lfae.api.models.entities.Role;
import com.lfae.api.security.LfaeUser;
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The session is stored with Java serialization, and the native image can only serialize classes
 * registered in NativeHints. This serializes what a real sign-in stores and lists any class missing
 * there, in seconds instead of a native build.
 */
class NativeHintsTest {

    private final RuntimeHints hints = new RuntimeHints();

    NativeHintsTest() {
        new NativeHints.Registrar().registerHints(hints, getClass().getClassLoader());
    }

    @Test
    void googlesSignInRequestCanBeSerialized() throws IOException {
        ClientRegistration google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId("test-client")
                .clientSecret("test-secret")
                .scope("openid", "email")
                .build();
        DefaultOAuth2AuthorizationRequestResolver resolver = new DefaultOAuth2AuthorizationRequestResolver(
                new InMemoryClientRegistrationRepository(google), "/api/oauth2/authorization");
        OAuth2AuthorizationRequest request =
                resolver.resolve(new MockHttpServletRequest("GET", "/api/oauth2/authorization/google"));
        assertThat(request).isNotNull();

        assertThat(missingHints(request)).isEmpty();
    }

    @Test
    void theSignedInSessionCanBeSerialized() throws IOException {
        // As OAuth2LoginAuthenticationFilter builds it after LfaeOidcUserService
        LfaeUser user = new LfaeUser(UUID.randomUUID(), Role.EDITOR);
        OAuth2AuthenticationToken token = new OAuth2AuthenticationToken(user, user.getAuthorities(), "google");
        token.setDetails(new WebAuthenticationDetails(new MockHttpServletRequest()));

        assertThat(missingHints(new SecurityContextImpl(token))).isEmpty();
    }

    /** Every class written while serializing the object that NativeHints doesn't register. */
    private List<String> missingHints(Object object) throws IOException {
        Set<Class<?>> written = new LinkedHashSet<>();
        try (ObjectOutputStream out = new ClassRecordingStream(written)) {
            out.writeObject(object);
        }

        List<String> missing = new ArrayList<>();
        for (Class<?> type : written) {
            if (!RuntimeHintsPredicates.serialization().onType(type).test(hints)) {
                missing.add(type.getName());
            }
        }
        return missing;
    }

    /** Java calls annotateClass once for each class it writes, superclasses included. */
    private static class ClassRecordingStream extends ObjectOutputStream {
        private final Set<Class<?>> written;

        ClassRecordingStream(Set<Class<?>> written) throws IOException {
            super(new ByteArrayOutputStream());
            this.written = written;
        }

        @Override
        protected void annotateClass(Class<?> type) {
            written.add(type);
        }
    }
}
