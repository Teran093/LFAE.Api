package com.lfae.api.storage;

import java.time.Instant;

/** A file found in storage: its key and when it was saved. */
public record StoredFile(String key, Instant savedAt) {
}
