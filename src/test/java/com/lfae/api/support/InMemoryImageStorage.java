package com.lfae.api.support;

import com.lfae.api.storage.ImageStorage;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Storage in a map, for tests that check which files were saved or deleted without touching the disk. */
public class InMemoryImageStorage implements ImageStorage {
    private final Map<String, byte[]> files = new LinkedHashMap<>();

    @Override
    public void save(String key, byte[] content, String contentType) {
        if (files.containsKey(key)) {
            throw new IllegalStateException("Key already in use: " + key);
        }
        files.put(key, content.clone());
    }

    @Override
    public void delete(String key) {
        files.remove(key);
    }

    public Set<String> keys() {
        return files.keySet();
    }

    public byte[] get(String key) {
        return files.get(key);
    }
}
