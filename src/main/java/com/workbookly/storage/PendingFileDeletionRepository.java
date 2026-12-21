package com.workbookly.storage;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PendingFileDeletionRepository extends JpaRepository<PendingFileDeletion, UUID> {
}
