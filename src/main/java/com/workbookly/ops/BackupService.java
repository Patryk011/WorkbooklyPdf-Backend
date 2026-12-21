package com.workbookly.ops;

import com.workbookly.ops.dto.LatestBackupResponse;
import com.workbookly.storage.StorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

@Service
@Transactional(readOnly = true)
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);

    private final BackupRecordRepository backupRecordRepository;
    private final StorageProperties storageProperties;
    private final Clock clock;

    public BackupService(
            BackupRecordRepository backupRecordRepository,
            StorageProperties storageProperties,
            Clock clock
    ) {
        this.backupRecordRepository = backupRecordRepository;
        this.storageProperties = storageProperties;
        this.clock = clock;
    }

    public LatestBackupResponse getLatestBackup() {
        Instant dbLatest = backupRecordRepository.findFirstByOrderByCreatedAtDesc()
                .map(BackupRecord::getCreatedAt)
                .orElse(null);
        Instant fileLatest = findNewestDumpTimestamp().orElse(null);

        if (dbLatest == null) {
            return new LatestBackupResponse(fileLatest);
        }
        if (fileLatest == null) {
            return new LatestBackupResponse(dbLatest);
        }
        return new LatestBackupResponse(fileLatest.isAfter(dbLatest) ? fileLatest : dbLatest);
    }

    @Transactional
    public LatestBackupResponse recordBackup(Instant timestamp) {
        Instant effective = timestamp != null ? timestamp : Instant.now(clock);
        BackupRecord saved = backupRecordRepository.save(new BackupRecord(UUID.randomUUID(), effective));
        log.atInfo().addKeyValue("backupId", saved.getId()).addKeyValue("createdAt", effective).log("Backup recorded");
        return new LatestBackupResponse(saved.getCreatedAt());
    }

    private Optional<Instant> findNewestDumpTimestamp() {
        Path backupsDir = storageProperties.backupsDir();
        if (backupsDir == null) {
            return Optional.empty();
        }
        Path normalized = backupsDir.toAbsolutePath().normalize();
        if (!Files.isDirectory(normalized)) {
            return Optional.empty();
        }
        try (Stream<Path> files = Files.list(normalized)) {
            return files
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".dump"))
                    .map(this::readModifiedInstant)
                    .flatMap(Optional::stream)
                    .max(Instant::compareTo);
        } catch (IOException ex) {
            log.atWarn().addKeyValue("backupsDir", normalized.toString()).setCause(ex).log("Unable to scan backups directory");
            return Optional.empty();
        }
    }

    private Optional<Instant> readModifiedInstant(Path path) {
        try {
            return Optional.of(Files.getLastModifiedTime(path).toInstant());
        } catch (IOException ex) {
            return Optional.empty();
        }
    }
}
