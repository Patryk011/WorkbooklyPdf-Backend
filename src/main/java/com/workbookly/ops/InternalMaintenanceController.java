package com.workbookly.ops;

import com.workbookly.ops.dto.CleanupSummaryResponse;
import com.workbookly.ops.dto.LatestBackupResponse;
import com.workbookly.ops.dto.RecordBackupRequest;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
@RequestMapping("/api/internal")
public class InternalMaintenanceController {

    public static final String CRON_TOKEN_HEADER = "X-Cron-Token";

    private final InternalMaintenanceService maintenanceService;
    private final BackupService backupService;

    public InternalMaintenanceController(
            InternalMaintenanceService maintenanceService,
            BackupService backupService
    ) {
        this.maintenanceService = maintenanceService;
        this.backupService = backupService;
    }

    @PostMapping("/demo/reset")
    public ResponseEntity<Void> resetDemo(
            @RequestHeader(value = CRON_TOKEN_HEADER, required = false) String cronToken,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        maintenanceService.verifyCronToken(cronToken, authorization);
        maintenanceService.resetDemoAndPurgeSessions();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/storage/cleanup")
    public ResponseEntity<CleanupSummaryResponse> cleanupStorage(
            @RequestHeader(value = CRON_TOKEN_HEADER, required = false) String cronToken,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        maintenanceService.verifyCronToken(cronToken, authorization);
        return ResponseEntity.ok(maintenanceService.retryPendingFileDeletions());
    }

    @PostMapping("/backups/record")
    public ResponseEntity<LatestBackupResponse> recordBackup(
            @RequestHeader(value = CRON_TOKEN_HEADER, required = false) String cronToken,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody(required = false) RecordBackupRequest request
    ) {
        maintenanceService.verifyCronToken(cronToken, authorization);
        LatestBackupResponse recorded = backupService.recordBackup(request != null ? request.createdAt() : null);
        return ResponseEntity.status(HttpStatus.CREATED).body(recorded);
    }
}
