package com.lfae.api.support;

import com.lfae.api.storage.ImageStorage;
import com.lfae.api.storage.StoredFile;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Storage in a map, for tests that check which files were saved or deleted without touching the disk. */
public class InMemoryImageStorage implements ImageStorage {
    private final Map<String, byte[]> files = new LinkedHashMap<>();
    private final Map<String, Instant> savedAt = new LinkedHashMap<>();

    @Override
    public void save(String key, byte[] content, String contentType) {
        if (files.containsKey(key)) {
            throw new IllegalStateException("Key already in use: " + key);
        }
        files.put(key, content.clone());
        savedAt.put(key, Instant.now());
    }

    @Override
    public Optional<byte[]> read(String key) {
        return Optional.ofNullable(files.get(key));
    }

    /** A file saved at that moment, for tests about old files. */
    public void put(String key, Instant savedAt) {
        files.put(key, new byte[] {1});
        this.savedAt.put(key, savedAt);
    }

    @Override
    public void delete(String key) {
        files.remove(key);
        savedAt.remove(key);
    }

    @Override
    public List<StoredFile> list() {
        return savedAt.entrySet().stream().map(file -> new StoredFile(file.getKey(), file.getValue())).toList();
    }

    public Set<String> keys() {
        return files.keySet();
    }

    public byte[] get(String key) {
        return files.get(key);
    }
}
