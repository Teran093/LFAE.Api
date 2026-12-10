package com.lfae.api.support;

import com.lfae.api.models.entities.Role;
import org.springframework.security.test.context.support.WithSecurityContext;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Runs the test signed in as a new dashboard user with this role, saved in users.
 * <p>
 * Use it instead of {@code @WithMockUser}: our controllers read an {@code LfaeUser}, and
 * {@code CurrentUserFilter} needs the user's row. The test must be {@code @Transactional}, so the
 * row is rolled back.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
@WithSecurityContext(factory = WithLfaeUserSecurityContextFactory.class)
public @interface WithLfaeUser {

    Role role() default Role.EDITOR;
}
