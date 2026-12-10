package com.lfae.api.support;

import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.UserRepository;

import java.time.Clock;
import java.util.UUID;

/** Creates dashboard users for tests, always with a unique example.com email. */
public final class TestUsers {

    private TestUsers() {
    }

    /** Saves an active user with this role, as if an owner had added them (no Google account yet). */
    public static User save(UserRepository userRepository, Clock clock, Role role) {
        String email = role.dbValue() + "-" + UUID.randomUUID() + "@example.com";
        return userRepository.saveAndFlush(new User(email, "Test " + role.dbValue(), role, null, clock.instant()));
    }
}
