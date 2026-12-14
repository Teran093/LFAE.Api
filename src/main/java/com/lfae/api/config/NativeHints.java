package com.lfae.api.config;

import com.lfae.api.models.entities.Role;
import com.lfae.api.security.LfaeUser;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.TypeReference;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponseType;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.UUID;

/**
 * Tells GraalVM about classes used only through reflection or serialization, which the native
 * image would leave out. Only the native build reads it; on the normal JVM it changes nothing.
 * A missing hint fails at runtime with an error naming the class to add here.
 */
@Configuration(proxyBeanMethods = false)
@ImportRuntimeHints(NativeHints.Registrar.class)
public class NativeHints {

    static class Registrar implements RuntimeHintsRegistrar {
        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            // Hibernate builds an array of each entity's id type when it starts (to load
            // several entities at once by id): UUID, Long and String are our id types.
            hints.reflection().registerType(UUID[].class);
            hints.reflection().registerType(Long[].class);
            hints.reflection().registerType(String[].class);

            // Spring's table for turning database error codes into exceptions (e.g. a duplicate
            // key); without it, it falls back to a rougher guess.
            hints.resources().registerPattern("org/springframework/jdbc/support/sql-error-codes.xml");
            // The schema that XML points to, and the list mapping its URL to the copy in Spring's
            // jar; without them Spring downloads it from the internet on every start.
            hints.resources().registerPattern("META-INF/spring.schemas");
            hints.resources().registerPattern("org/springframework/beans/factory/xml/spring-beans.xsd");

            // Spring Session stores these with Java serialization. NativeHintsTest lists any class
            // a sign-in writes that is missing here.
            registerGoogleSignInRequest(hints);
            registerSignedInSession(hints);
            registerCollections(hints);

            registerFlywayErrors(hints);
        }

        /**
         * When the database can't be reached, Flyway asks these classes (by reflection) whether
         * they describe the error. Without them the log shows a NoSuchMethodException instead of
         * the real cause, e.g. that Neon is unreachable.
         */
        private void registerFlywayErrors(RuntimeHints hints) {
            String[] flywayErrors = {
                    "org.flywaydb.core.internal.exception.sqlExceptions.FlywaySqlNoIntegratedAuthException",
                    "org.flywaydb.core.internal.exception.sqlExceptions.FlywaySqlNoDriversForInteractiveAuthException",
                    "org.flywaydb.core.internal.exception.sqlExceptions.FlywaySqlServerUntrustedCertificateSqlException",
            };
            for (String className : flywayErrors) {
                hints.reflection().registerType(TypeReference.of(className), MemberCategory.INVOKE_PUBLIC_METHODS);
            }
        }

        /** Kept in the session between the click on "Sign in with Google" and Google's answer. */
        private void registerGoogleSignInRequest(RuntimeHints hints) {
            hints.serialization().registerType(OAuth2AuthorizationRequest.class);
            hints.serialization().registerType(AuthorizationGrantType.class);
            hints.serialization().registerType(OAuth2AuthorizationResponseType.class);
        }

        /** The SecurityContext kept for the 8 hours of a session. */
        private void registerSignedInSession(RuntimeHints hints) {
            hints.serialization().registerType(SecurityContextImpl.class);
            hints.serialization().registerType(OAuth2AuthenticationToken.class);
            hints.serialization().registerType(AbstractAuthenticationToken.class);
            hints.serialization().registerType(WebAuthenticationDetails.class);
            hints.serialization().registerType(LfaeUser.class);
            hints.serialization().registerType(UUID.class);
            hints.serialization().registerType(Role.class);
            hints.serialization().registerType(Enum.class);
            hints.serialization().registerType(SimpleGrantedAuthority.class);
            // Not written by our OIDC sign-in today, but Spring adds it for other kinds of sign-in
            hints.serialization().registerType(FactorGrantedAuthority.class);
        }

        /** The lists, sets and maps inside both. The Collections$… wrappers are private classes. */
        private void registerCollections(RuntimeHints hints) {
            hints.serialization().registerType(ArrayList.class);
            hints.serialization().registerType(HashMap.class);
            hints.serialization().registerType(LinkedHashMap.class);
            hints.serialization().registerType(HashSet.class);
            hints.serialization().registerType(LinkedHashSet.class);
            hints.serialization().registerType(TypeReference.of("java.util.Collections$UnmodifiableCollection"));
            hints.serialization().registerType(TypeReference.of("java.util.Collections$UnmodifiableList"));
            hints.serialization().registerType(TypeReference.of("java.util.Collections$UnmodifiableSet"));
            hints.serialization().registerType(TypeReference.of("java.util.Collections$UnmodifiableMap"));
        }
    }
}
