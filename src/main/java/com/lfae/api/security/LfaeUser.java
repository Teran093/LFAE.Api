package com.lfae.api.security;

import com.lfae.api.models.entities.Role;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The signed-in dashboard user as the session stores it: only our user id and role, nothing from Google.
 */
public record LfaeUser(UUID id, Role role) implements OidcUser, Serializable {

    @Override
    public Map<String, Object> getClaims() {
        return Map.of();
    }

    @Override
    public @Nullable OidcUserInfo getUserInfo() {
        return null;
    }

    // Only Google logout and token refresh read it, and we use neither: fail loudly instead of returning null
    @Override
    public OidcIdToken getIdToken() {
        throw new UnsupportedOperationException("LfaeUser doesn't keep Google's ID token");
    }

    @Override
    public Map<String, Object> getAttributes() {
        return Map.of();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    // Spring Session indexes sessions by this name, so all of a user's sessions can be found and ended
    @Override
    public String getName() {
        return id.toString();
    }
}