package com.workbookly.ops;

import com.workbookly.auth.AuthService;
import com.workbookly.auth.SecurityProperties;
import com.workbookly.auth.SessionService;
import com.workbookly.common.ApiException;
import com.workbookly.common.ProblemCode;
import com.workbookly.ops.dto.CleanupSummaryResponse;
import com.workbookly.storage.FileStorage;
import com.workbookly.storage.PendingFileDeletion;
import com.workbookly.storage.PendingFileDeletionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@Service
public class InternalMaintenanceService {

    private static final Logger log = LoggerFactory.getLogger(InternalMaintenanceService.class);

    private final SecurityProperties securityProperties;
    private final AuthService authService;
    private final SessionService sessionService;
    private final PendingFileDeletionRepository pendingDeletionRepository;
    private final FileStorage fileStorage;

    public InternalMaintenanceService(
            SecurityProperties securityProperties,
            AuthService authService,
            SessionService sessionService,
            PendingFileDeletionRepository pendingDeletionRepository,
            FileStorage fileStorage
    ) {
        this.securityProperties = securityProperties;
        this.authService = authService;
        this.sessionService = sessionService;
        this.pendingDeletionRepository = pendingDeletionRepository;
        this.fileStorage = fileStorage;
    }

    public void verifyCronToken(String headerToken, String authorizationHeader) {
        String configured = securityProperties.cronToken();
        if (configured == null || configured.isBlank()) {
            throw ApiException.unauthorized(ProblemCode.UNAUTHENTICATED, "Internal cron token is not configured");
        }
        String candidate = resolveCandidateToken(headerToken, authorizationHeader);
        if (candidate == null || candidate.isBlank()) {
            throw ApiException.unauthorized(ProblemCode.UNAUTHENTICATED, "Missing cron token");
        }
        boolean valid = MessageDigest.isEqual(
                configured.getBytes(StandardCharsets.UTF_8),
                candidate.getBytes(StandardCharsets.UTF_8)
        );
        if (!valid) {
            throw ApiException.unauthorized(ProblemCode.UNAUTHENTICATED, "Invalid cron token");
        }
    }

    @Transactional
    public void resetDemoAndPurgeSessions() {
        authService.forceResetDemoData();
        sessionService.purgeExpiredSessions();
    }

    @Transactional
    public CleanupSummaryResponse retryPendingFileDeletions() {
        List<PendingFileDeletion> pendingItems = pendingDeletionRepository.findAll();
        int deleted = 0;
        int failed = 0;

        for (PendingFileDeletion pending : pendingItems) {
            try {
                fileStorage.deleteIfExists(pending.getStorageKey());
                pendingDeletionRepository.delete(pending);
                deleted++;
            } catch (RuntimeException ex) {
                pending.recordRetryFailure(ex.getMessage());
                pendingDeletionRepository.save(pending);
                failed++;
                log.atWarn()
                        .addKeyValue("storageKey", pending.getStorageKey())
                        .addKeyValue("attempts", pending.getAttempts())
                        .setCause(ex)
                        .log("Retry of pending file deletion failed");
            }
        }
        return new CleanupSummaryResponse(pendingItems.size(), deleted, failed);
    }

    private String resolveCandidateToken(String headerToken, String authorizationHeader) {
        if (headerToken != null && !headerToken.isBlank()) {
            return headerToken.trim();
        }
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            return authorizationHeader.substring("Bearer ".length()).trim();
        }
        return null;
    }
}
