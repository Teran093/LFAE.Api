package com.lfae.api.security;

import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Checks the signed-in user against the users table on every request: the session's copy of the role
 * can be stale. A missing or deactivated user loses the session; a changed role applies at once.
 * Not a bean, or Spring Boot would also run it outside the security chain.
 */
public class CurrentUserFilter extends OncePerRequestFilter {
    private final UserRepository userRepository;

    public CurrentUserFilter(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        // Only signed-in requests: visitors cost no query
        if (authentication != null && authentication.getPrincipal() instanceof LfaeUser sessionUser) {
            Optional<User> user = userRepository.findById(sessionUser.id());

            if (user.isEmpty() || !user.get().isActive()) {
                // Deletes the spring_session row; the request goes on as anonymous (401 on private routes)
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                SecurityContextHolder.clearContext();
            } else if (user.get().getRole() != sessionUser.role()) {
                // Only for this request: the next one corrects it again, so the session needn't be rewritten
                LfaeUser currentUser = new LfaeUser(sessionUser.id(), user.get().getRole());
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        currentUser, null, currentUser.getAuthorities()));
                SecurityContextHolder.setContext(context);
            }
        }

        filterChain.doFilter(request, response);
    }
}
