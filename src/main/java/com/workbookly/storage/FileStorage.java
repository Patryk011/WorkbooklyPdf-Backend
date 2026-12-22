package com.workbookly.storage;

import org.springframework.core.io.Resource;

import java.io.InputStream;

public interface FileStorage {

    record StoredFile(Resource resource, long sizeBytes, String contentType) {
    }

    void store(String storageKey, InputStream content);

    StoredFile load(String storageKey);

    boolean deleteIfExists(String storageKey);

    boolean exists(String storageKey);
}
