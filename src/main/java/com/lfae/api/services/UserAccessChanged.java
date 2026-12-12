package com.lfae.api.services;

import java.util.UUID;

/**
 * Published by UserService when a user loses access (deactivated; unlinked from Google in 6.6).
 * UserAccessChangedListener ends their sessions once the change is committed.
 */
public record UserAccessChanged(UUID userId) {
}
