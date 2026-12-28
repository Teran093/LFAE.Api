package com.lfae.api.utils;

import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.UserRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** What the trash of the churches and the one of the events have in common. */
public final class Trash {
    /** How long something stays in the trash before the weekly housekeeping deletes it for good. */
    public static final Duration TIME_IN_TRASH = Duration.ofDays(90);

    private Trash() {
    }

    /** When the housekeeping deletes for good what was trashed at that moment. */
    public static Instant purgeAt(Instant deletedAt) {
        return deletedAt.plus(TIME_IN_TRASH);
    }

    /** The names of who trashed each thing, as they read today, in one query. */
    public static Map<UUID, String> namesOfWho(UserRepository userRepository, Collection<UUID> deletedBy) {
        Map<UUID, String> names = new HashMap<>();
        for (User user : userRepository.findAllById(deletedBy)) {
            names.put(user.getId(), user.getDisplayName());
        }
        return names;
    }
}
