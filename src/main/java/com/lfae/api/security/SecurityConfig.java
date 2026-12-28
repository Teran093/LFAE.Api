package com.lfae.api.security;

import com.lfae.api.repositories.ActivityLogRepository;
import com.lfae.api.repositories.UserRepository;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;

/**
 * Who may call each endpoint, and how the dashboard signs in with Google.
 * Every new endpoint needs its rule here: anything without one is refused.
 */
@Configuration
public class SecurityConfig {
    // Under /api so the dev proxy and the Worker forward them to the API (Spring's defaults have no /api)
    private static final String AUTHORIZATION_BASE_URI = "/api/oauth2/authorization";
    private static final String REDIRECTION_URI = "/api/login/oauth2/code/*";
    private static final String HOUSEKEEPING_URI = "/api/internal/housekeeping";

    /** The filter chain every request goes through before it reaches a controller. */
    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            LfaeOidcUserService lfaeOidcUserService,
            ClientRegistrationRepository clientRegistrationRepository,
            Clock clock,
            UserRepository userRepository,
            ActivityLogRepository activityLogRepository,
            @Value("${server.servlet.session.timeout}") Duration sessionTimeout,
            // Two beans have this type; this one runs the @ExceptionHandler methods
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver
    ) throws Exception {
        // The first matching rule wins: specific rules first, the catch-all denyAll last
        http.authorizeHttpRequests(auth -> auth
                // Lets a real error reach /error, instead of turning into a misleading 401/403
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                // The signed-in user, whatever their role
                .requestMatchers(HttpMethod.GET, "/api/me").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/me/sessions/revoke").authenticated()
                // Languages
                .requestMatchers(HttpMethod.GET, "/api/languages").permitAll()
                .requestMatchers(HttpMethod.PUT, "/api/languages/*").hasRole("OWNER")
                // Countries: anyone reads them; owners change them under /api/dashboard/countries
                .requestMatchers(HttpMethod.GET, "/api/countries").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/dashboard/countries", "/api/dashboard/countries/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/dashboard/countries").hasRole("OWNER")
                .requestMatchers(HttpMethod.PUT, "/api/dashboard/countries/*").hasRole("OWNER")
                .requestMatchers(HttpMethod.DELETE, "/api/dashboard/countries/*").hasRole("OWNER")
                // Churches on the public website: read-only; writes go through /api/dashboard
                .requestMatchers(HttpMethod.GET, "/api/churches", "/api/churches/*").permitAll()
                // Events on the public website, read-only too
                .requestMatchers(HttpMethod.GET, "/api/events", "/api/events/*").permitAll()
                // The local photos (LocalImagesConfig); in production nothing answers here: R2 serves them
                .requestMatchers(HttpMethod.GET, "/images/**").permitAll()
                // Dashboard users: owners only
                .requestMatchers(HttpMethod.GET, "/api/dashboard/users", "/api/dashboard/users/*").hasRole("OWNER")
                .requestMatchers(HttpMethod.POST, "/api/dashboard/users").hasRole("OWNER")
                .requestMatchers(HttpMethod.PATCH, "/api/dashboard/users/*").hasRole("OWNER")
                .requestMatchers(HttpMethod.POST,
                        "/api/dashboard/users/*/sessions/revoke",
                        "/api/dashboard/users/*/google/unlink").hasRole("OWNER")
                // The churches' trash: owners only. Before churches/*, which would let everyone read it
                .requestMatchers(HttpMethod.GET, "/api/dashboard/churches/trash").hasRole("OWNER")
                .requestMatchers(HttpMethod.POST, "/api/dashboard/churches/trash/*/restore").hasRole("OWNER")
                .requestMatchers(HttpMethod.DELETE, "/api/dashboard/churches/trash/*").hasRole("OWNER")
                // Dashboard churches: everyone signed in reads them, owners and editors write.
                // The slug suggestion goes first: churches/* would open it to contributors too
                .requestMatchers(HttpMethod.GET, "/api/dashboard/churches/slug-suggestion").hasAnyRole("OWNER", "EDITOR")
                .requestMatchers(HttpMethod.GET, "/api/dashboard/churches", "/api/dashboard/churches/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/dashboard/churches").hasAnyRole("OWNER", "EDITOR")
                .requestMatchers(HttpMethod.PUT, "/api/dashboard/churches/*").hasAnyRole("OWNER", "EDITOR")
                .requestMatchers(HttpMethod.DELETE, "/api/dashboard/churches/*").hasAnyRole("OWNER", "EDITOR")
                // A church's photos: owners and editors (contributors add none, Isaac 2026-12-22)
                .requestMatchers(HttpMethod.POST, "/api/dashboard/churches/*/images").hasAnyRole("OWNER", "EDITOR")
                .requestMatchers(HttpMethod.PUT, "/api/dashboard/churches/*/images/*").hasAnyRole("OWNER", "EDITOR")
                .requestMatchers(HttpMethod.PUT, "/api/dashboard/churches/*/gallery").hasAnyRole("OWNER", "EDITOR")
                .requestMatchers(HttpMethod.DELETE, "/api/dashboard/churches/*/images/*").hasAnyRole("OWNER", "EDITOR")
                // Events' trash: owners only. Before the rule for one event, whose * would let everyone read it
                .requestMatchers(HttpMethod.GET, "/api/dashboard/events/trash").hasRole("OWNER")
                .requestMatchers(HttpMethod.POST, "/api/dashboard/events/trash/*/restore").hasRole("OWNER")
                .requestMatchers(HttpMethod.DELETE, "/api/dashboard/events/trash/*").hasRole("OWNER")
                .requestMatchers(HttpMethod.DELETE, "/api/dashboard/events/*").hasAnyRole("OWNER", "EDITOR")
                // Events: contributors write and publish them too (Isaac, 2026-12-28)
                .requestMatchers(HttpMethod.GET, "/api/dashboard/events", "/api/dashboard/events/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/dashboard/events", "/api/dashboard/events/*/duplicate").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/dashboard/events/*", "/api/dashboard/events/*/published").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/dashboard/events/*/cover").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/dashboard/events/*/cover/*").authenticated()
                .requestMatchers(HttpMethod.DELETE, "/api/dashboard/events/*/cover/*").authenticated()
                // Meeting types: everyone signed in reads them, owners and editors add them, only owners
                // rename, replace or delete them
                .requestMatchers(HttpMethod.GET, "/api/dashboard/meeting-types", "/api/dashboard/meeting-types/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/dashboard/meeting-types").hasAnyRole("OWNER", "EDITOR")
                .requestMatchers(HttpMethod.PUT, "/api/dashboard/meeting-types/*").hasRole("OWNER")
                .requestMatchers(HttpMethod.POST, "/api/dashboard/meeting-types/*/replace").hasRole("OWNER")
                .requestMatchers(HttpMethod.DELETE, "/api/dashboard/meeting-types/*").hasRole("OWNER")
                // Activity log: owners only
                .requestMatchers(HttpMethod.GET, "/api/dashboard/activity").hasRole("OWNER")
                // Weekly housekeeping: called by a GitHub Action, it checks its own token
                .requestMatchers(HttpMethod.POST, HOUSEKEEPING_URI).permitAll()
                .anyRequest().denyAll()
        );

        // Rejections happen in filters, before any controller: hand them to GlobalExceptionHandler
        // so they get the same ProblemDetail as every other error (401, 403), never a redirect
        http.exceptionHandling(e -> e
                .authenticationEntryPoint((request, response, authException) ->
                        handlerExceptionResolver.resolveException(request, response, null, authException))
                .accessDeniedHandler((request, response, accessDeniedException) ->
                        handlerExceptionResolver.resolveException(request, response, null, accessDeniedException))
        );

        // Saving the refused request for later would create a spring_session row for every visitor
        http.requestCache(cache -> cache.disable());

        // Before the filter that reads the signed-in user from the session, so an expired one is
        // already gone and the request runs as anonymous
        http.addFilterBefore(new SessionMaxAgeFilter(clock), SecurityContextHolderFilter.class);

        // After the user is loaded from the session and before the anonymous fallback and the route
        // rules, so the rules see the role and active flag users holds now
        http.addFilterBefore(new CurrentUserFilter(userRepository), AnonymousAuthenticationFilter.class);

        // Writes need the XSRF-TOKEN cookie copied into an X-XSRF-TOKEN header, which Angular's
        // HttpClient does by itself. Another site can't read the cookie, so it can't forge a write.
        // The only exception, housekeeping, uses a token header and no cookie: nothing to forge
        http.csrf(csrf -> csrf.spa().ignoringRequestMatchers(HOUSEKEEPING_URI));

        // POST only (CSRF is on). Answered by LogoutFilter before the rules above, so it needs none;
        // without a session it's a plain 204. Spring deletes the session and expires the cookie
        http.logout(logout -> logout
                .logoutUrl("/api/logout")
                .addLogoutHandler(new LogoutActivityHandler(activityLogRepository, clock))
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
        );

        // Always /dashboard after signing in: the API takes no "return to" address (open redirect)
        http.oauth2Login(oauth2 -> oauth2
                .authorizationEndpoint(a -> a
                        .baseUri(AUTHORIZATION_BASE_URI)
                        .authorizationRequestResolver(selectAccountResolver(clientRegistrationRepository))
                        // Also read back on Google's callback: the same instance must save and load
                        .authorizationRequestRepository(new ShortLivedAuthorizationRequestRepository()))
                .redirectionEndpoint(r -> r.baseUri(REDIRECTION_URI))
                .userInfoEndpoint(u -> u.oidcUserService(lfaeOidcUserService))
                // No details in the session: Spring's default keeps the visitor's IP address there
                .authenticationDetailsSource(request -> null)
                // Google's access token isn't kept anywhere: we never call Google after signing in
                .authorizedClientRepository(new NoOpAuthorizedClientRepository())
                .successHandler((request, response, authentication) -> {
                    // The session started for the login lives 10 minutes, and signing in keeps it
                    // (with a new id): give it the normal timeout back
                    request.getSession().setMaxInactiveInterval((int) sessionTimeout.toSeconds());
                    response.sendRedirect("/dashboard");
                })
                .failureHandler(SecurityConfig::redirectToLoginError)
        );

        return http.build();
    }

    /** Makes Google always show the account chooser, so nobody is refused for the wrong account. */
    private static OAuth2AuthorizationRequestResolver selectAccountResolver(
            ClientRegistrationRepository clientRegistrationRepository
    ) {
        DefaultOAuth2AuthorizationRequestResolver resolver =
                new DefaultOAuth2AuthorizationRequestResolver(clientRegistrationRepository, AUTHORIZATION_BASE_URI);
        resolver.setAuthorizationRequestCustomizer(builder -> builder
                .additionalParameters(params -> params.put("prompt", "select_account")));
        return resolver;
    }

    /**
     * Sends a failed login back to the client's login page: {@code no_access} when our rules refused
     * it, {@code failed} for anything else (cancelled at Google, a technical error).
     */
    private static void redirectToLoginError(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception
    ) throws IOException {
        boolean noAccess = exception instanceof OAuth2AuthenticationException oauth2Exception
                && LfaeOidcUserService.NO_ACCESS.equals(oauth2Exception.getError().getErrorCode());

        String error = noAccess ? LfaeOidcUserService.NO_ACCESS : "failed";
        response.sendRedirect("/dashboard/login?error=" + error);
    }
}
