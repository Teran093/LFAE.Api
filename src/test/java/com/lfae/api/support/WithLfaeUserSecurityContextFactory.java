package com.lfae.api.support;

import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.security.LfaeUser;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.test.context.support.WithSecurityContextFactory;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.util.UUID;

/** Builds the security context of {@link WithLfaeUser}: a saved user and the same token a real login creates. */
public class WithLfaeUserSecurityContextFactory implements WithSecurityContextFactory<WithLfaeUser> {

    private final UserRepository userRepository;
    private final Clock clock;

    // Spring Security creates this factory with the test's application context, so it can inject beans
    public WithLfaeUserSecurityContextFactory(UserRepository userRepository, Clock clock) {
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Override
    public SecurityContext createSecurityContext(WithLfaeUser annotation) {
        // Outside a transaction the user would be committed and left in lfae_test
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("@WithLfaeUser needs a @Transactional test");
        }
        String email = annotation.role().dbValue() + "-" + UUID.randomUUID() + "@example.com";
        User user = userRepository.saveAndFlush(
                new User(email, "Test " + annotation.role().dbValue(), annotation.role(), null, clock.instant()));

        LfaeUser principal = new LfaeUser(user.getId(), user.getRole());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "google"));
        return context;
    }
}
