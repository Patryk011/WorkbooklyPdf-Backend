package com.workbookly.storage;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "pending_file_deletion")
public class PendingFileDeletion {

    @Id
    private UUID id;

    @Column(name = "storage_key", nullable = false, length = 512)
    private String storageKey;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PendingFileDeletion() {
    }

    public PendingFileDeletion(UUID id, String storageKey, String lastError, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.storageKey = Objects.requireNonNull(storageKey);
        this.attempts = 1;
        this.lastError = lastError;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public void recordRetryFailure(String error) {
        this.attempts++;
        this.lastError = error;
    }

    public UUID getId() {
        return id;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public int getAttempts() {
        return attempts;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
