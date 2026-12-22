package com.workbookly.ops;

import com.workbookly.auth.AuthService;
import com.workbookly.auth.LoginRateLimiter;
import com.workbookly.auth.SessionService;
import com.workbookly.ops.dto.CleanupSummaryResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ScheduledMaintenanceJob {

    private static final Logger log = LoggerFactory.getLogger(ScheduledMaintenanceJob.class);

    private final LoginRateLimiter loginRateLimiter;
    private final SessionService sessionService;
    private final InternalMaintenanceService maintenanceService;
    private final AuthService authService;

    public ScheduledMaintenanceJob(
            LoginRateLimiter loginRateLimiter,
            SessionService sessionService,
            InternalMaintenanceService maintenanceService,
            AuthService authService
    ) {
        this.loginRateLimiter = loginRateLimiter;
        this.sessionService = sessionService;
        this.maintenanceService = maintenanceService;
        this.authService = authService;
    }

    @Scheduled(
            fixedDelayString = "${app.maintenance.cleanup-interval:PT15M}",
            initialDelayString = "${app.maintenance.initial-delay:PT2M}"
    )
    public void runPeriodicCleanup() {
        int evictedIps = loginRateLimiter.evictStaleEntries();
        sessionService.purgeExpiredSessions();
        CleanupSummaryResponse storageCleanup = maintenanceService.retryPendingFileDeletions();
        boolean demoReset = authService.resetDemoDataIfDue();

        if (evictedIps > 0 || storageCleanup.processed() > 0 || demoReset) {
            log.atInfo()
                    .addKeyValue("evictedRateLimitIps", evictedIps)
                    .addKeyValue("deletedOrphanFiles", storageCleanup.deleted())
                    .addKeyValue("failedOrphanFiles", storageCleanup.failed())
                    .addKeyValue("demoReset", demoReset)
                    .log("Periodic maintenance completed");
        }
    }
}
