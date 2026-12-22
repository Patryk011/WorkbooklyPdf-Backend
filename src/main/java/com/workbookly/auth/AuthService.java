package com.workbookly.auth;

import com.workbookly.auth.dto.ConfirmTotpRequest;
import com.workbookly.auth.dto.LoginRequest;
import com.workbookly.auth.dto.RecoveryCodesResponse;
import com.workbookly.auth.dto.TotpSetupResponse;
import com.workbookly.auth.dto.VerifyTotpRequest;
import com.workbookly.common.ApiException;
import com.workbookly.common.ProblemCode;
import com.workbookly.user.AppUser;
import com.workbookly.user.AppUserRepository;
import com.workbookly.user.Role;
import com.workbookly.user.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final Pattern SIX_DIGITS = Pattern.compile("^\\d{6}$");
    private static final Duration DEMO_RESET_INTERVAL = Duration.ofHours(24);

    private final AppUserRepository userRepository;
    private final RecoveryCodeRepository recoveryCodeRepository;
    private final UserService userService;
    private final SessionService sessionService;
    private final TotpService totpService;
    private final TotpCryptoService totpCryptoService;
    private final QrCodeService qrCodeService;
    private final LoginRateLimiter rateLimiter;
    private final PasswordEncoder passwordEncoder;
    private final SecurityProperties properties;
    private final Clock clock;
    private final ObjectProvider<DemoDataResetter> demoDataResetterProvider;
    private final String dummyHash;

    public AuthService(
            AppUserRepository userRepository,
            RecoveryCodeRepository recoveryCodeRepository,
            UserService userService,
            SessionService sessionService,
            TotpService totpService,
            TotpCryptoService totpCryptoService,
            QrCodeService qrCodeService,
            LoginRateLimiter rateLimiter,
            PasswordEncoder passwordEncoder,
            SecurityProperties properties,
            Clock clock,
            ObjectProvider<DemoDataResetter> demoDataResetterProvider
    ) {
        this.userRepository = userRepository;
        this.recoveryCodeRepository = recoveryCodeRepository;
        this.userService = userService;
        this.sessionService = sessionService;
        this.totpService = totpService;
        this.totpCryptoService = totpCryptoService;
        this.qrCodeService = qrCodeService;
        this.rateLimiter = rateLimiter;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.clock = clock;
        this.demoDataResetterProvider = demoDataResetterProvider;
        this.dummyHash = passwordEncoder.encode("workbookly-constant-time-dummy-password");
    }

    public record LoginOutcome(boolean totpRequired, ResponseCookie sessionCookie) {
    }

    @Transactional(noRollbackFor = ApiException.class)
    public LoginOutcome login(LoginRequest request, String clientIp, String currentSessionToken) {
        rateLimiter.checkAndRecord(clientIp);
        Instant now = Instant.now(clock);
        String username = request.username().trim();
        Optional<AppUser> maybeUser = userRepository.findByUsername(username);
        if (maybeUser.isEmpty() || maybeUser.get().getRole() == Role.DEMO) {
            passwordEncoder.matches(request.password(), dummyHash);
            log.atWarn().addKeyValue("ip", clientIp).log("Login failed for unknown or non-password account");
            throw ApiException.unauthorized(ProblemCode.INVALID_CREDENTIALS, "Invalid username or password");
        }
        AppUser user = maybeUser.get();
        if (user.isLocked(now)) {
            throw ApiException.accountLocked(user.getLockedUntil());
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            boolean locked = user.recordFailedAttempt(
                    now,
                    properties.maxFailedAttempts(),
                    Duration.ofMinutes(properties.lockoutMinutes())
            );
            userRepository.save(user);
            log.atWarn()
                    .addKeyValue("userId", user.getId())
                    .addKeyValue("ip", clientIp)
                    .addKeyValue("locked", locked)
                    .log("Invalid password attempt");
            if (locked) {
                throw ApiException.accountLocked(user.getLockedUntil());
            }
            throw ApiException.unauthorized(ProblemCode.INVALID_CREDENTIALS, "Invalid username or password");
        }
        if (properties.totpRequired() && user.isTotpEnabled()) {
            ResponseCookie cookie = sessionService.createSession(user, false, currentSessionToken);
            log.atInfo().addKeyValue("userId", user.getId()).log("Password verified, awaiting TOTP");
            return new LoginOutcome(true, cookie);
        }
        user.recordSuccessfulLogin(now);
        userRepository.save(user);
        ResponseCookie cookie = sessionService.createSession(user, true, currentSessionToken);
        log.atInfo().addKeyValue("userId", user.getId()).log("User login succeeded");
        return new LoginOutcome(false, cookie);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public ResponseCookie verifyTotp(VerifyTotpRequest request, AuthenticatedUser pendingUser, String clientIp) {
        rateLimiter.checkAndRecord(clientIp);
        if (pendingUser == null || pendingUser.fullyAuthenticated()) {
            throw ApiException.unauthorized(ProblemCode.UNAUTHENTICATED, "No pending TOTP session");
        }
        Instant now = Instant.now(clock);
        AppUser user = userRepository.findById(pendingUser.id())
                .orElseThrow(() -> ApiException.unauthorized(ProblemCode.UNAUTHENTICATED, "User not found"));
        if (user.isLocked(now)) {
            throw ApiException.accountLocked(user.getLockedUntil());
        }
        if (!user.isTotpEnabled() || user.getTotpSecretEnc() == null) {
            throw ApiException.unauthorized(ProblemCode.INVALID_CODE, "2FA is not enabled for this account");
        }
        String normalizedCode = request.code().trim().toUpperCase();
        boolean verified = verifyTotpOrRecoveryCode(user, normalizedCode, now);
        if (!verified) {
            boolean locked = user.recordFailedAttempt(
                    now,
                    properties.maxFailedAttempts(),
                    Duration.ofMinutes(properties.lockoutMinutes())
            );
            userRepository.save(user);
            log.atWarn()
                    .addKeyValue("userId", user.getId())
                    .addKeyValue("ip", clientIp)
                    .addKeyValue("locked", locked)
                    .log("Invalid TOTP verification attempt");
            if (locked) {
                throw ApiException.accountLocked(user.getLockedUntil());
            }
            throw ApiException.unauthorized(ProblemCode.INVALID_CODE, "Invalid verification code");
        }
        user.recordSuccessfulLogin(now);
        userRepository.save(user);
        ResponseCookie cookie = sessionService.rotateSession(user, true, pendingUser.sessionIdHash());
        log.atInfo().addKeyValue("userId", user.getId()).log("TOTP verification succeeded");
        return cookie;
    }

    @Transactional
    public ResponseCookie loginDemo(String currentSessionToken) {
        AppUser demoUser = userService.ensureDemoUser();
        Instant now = Instant.now(clock);
        if (demoUser.getDemoResetAt() == null
                || Duration.between(demoUser.getDemoResetAt(), now).compareTo(DEMO_RESET_INTERVAL) >= 0) {
            resetDemoData(demoUser, now);
        }
        demoUser.recordSuccessfulLogin(now);
        userRepository.save(demoUser);
        ResponseCookie cookie = sessionService.createSession(demoUser, true, currentSessionToken);
        log.atInfo().addKeyValue("userId", demoUser.getId()).log("Demo login succeeded");
        return cookie;
    }

    @Transactional
    public void forceResetDemoData() {
        AppUser demoUser = userService.ensureDemoUser();
        resetDemoData(demoUser, Instant.now(clock));
        userRepository.save(demoUser);
    }

    @Transactional
    public boolean resetDemoDataIfDue() {
        Optional<AppUser> maybeDemo = userRepository.findFirstByRole(Role.DEMO);
        if (maybeDemo.isEmpty()) {
            return false;
        }
        AppUser demoUser = maybeDemo.get();
        Instant now = Instant.now(clock);
        if (demoUser.getDemoResetAt() != null
                && Duration.between(demoUser.getDemoResetAt(), now).compareTo(DEMO_RESET_INTERVAL) >= 0) {
            resetDemoData(demoUser, now);
            userRepository.save(demoUser);
            return true;
        }
        return false;
    }

    @Transactional
    public ResponseCookie logout(String currentSessionToken) {
        return sessionService.invalidateSession(currentSessionToken);
    }

    @Transactional
    public TotpSetupResponse setupTotp(AuthenticatedUser currentUser) {
        if (currentUser.role() == Role.DEMO) {
            throw ApiException.forbidden("Demo account cannot configure 2FA");
        }
        AppUser user = userRepository.findById(currentUser.id())
                .orElseThrow(() -> ApiException.unauthorized(ProblemCode.UNAUTHENTICATED, "User not found"));
        if (user.isTotpEnabled()) {
            throw ApiException.validation("2FA is already enabled");
        }
        String secret = totpService.generateSecret();
        user.storePendingTotpSecret(totpCryptoService.encrypt(secret));
        userRepository.save(user);
        String otpAuthUri = totpService.buildOtpAuthUri(properties.totpIssuer(), user.getUsername(), secret);
        String qrDataUri = qrCodeService.generateSvgDataUri(otpAuthUri);
        log.atInfo().addKeyValue("userId", user.getId()).log("TOTP setup initialized");
        return new TotpSetupResponse(secret, qrDataUri);
    }

    @Transactional
    public RecoveryCodesResponse confirmTotp(AuthenticatedUser currentUser, ConfirmTotpRequest request) {
        if (currentUser.role() == Role.DEMO) {
            throw ApiException.forbidden("Demo account cannot configure 2FA");
        }
        AppUser user = userRepository.findById(currentUser.id())
                .orElseThrow(() -> ApiException.unauthorized(ProblemCode.UNAUTHENTICATED, "User not found"));
        if (user.isTotpEnabled()) {
            throw ApiException.validation("2FA is already enabled");
        }
        if (user.getTotpSecretEnc() == null) {
            throw ApiException.validation("TOTP setup has not been started");
        }
        String secret = totpCryptoService.decrypt(user.getTotpSecretEnc());
        OptionalLong matchedStep = totpService.verifyCode(secret, request.code().trim(), Instant.now(clock), null);
        if (matchedStep.isEmpty()) {
            throw ApiException.badRequest(ProblemCode.INVALID_CODE, "Invalid 6-digit verification code");
        }
        user.activateTotp(matchedStep.getAsLong());
        userRepository.save(user);
        recoveryCodeRepository.deleteByUserId(user.getId());
        List<String> plaintextCodes = totpService.generateRecoveryCodes();
        List<RecoveryCode> entities = plaintextCodes.stream()
                .map(code -> new RecoveryCode(UUID.randomUUID(), user, passwordEncoder.encode(code)))
                .toList();
        recoveryCodeRepository.saveAll(entities);
        log.atInfo().addKeyValue("userId", user.getId()).log("TOTP 2FA enabled");
        return new RecoveryCodesResponse(plaintextCodes);
    }

    private boolean verifyTotpOrRecoveryCode(AppUser user, String code, Instant now) {
        if (SIX_DIGITS.matcher(code).matches()) {
            String secret = totpCryptoService.decrypt(user.getTotpSecretEnc());
            OptionalLong matchedStep = totpService.verifyCode(secret, code, now, user.getLastTotpStep());
            if (matchedStep.isPresent()) {
                user.recordTotpStep(matchedStep.getAsLong());
                return true;
            }
            return false;
        }
        List<RecoveryCode> unusedCodes = recoveryCodeRepository.findByUserIdAndUsedAtIsNull(user.getId());
        for (RecoveryCode candidate : unusedCodes) {
            if (passwordEncoder.matches(code, candidate.getCodeHash())) {
                candidate.markUsed(now);
                recoveryCodeRepository.save(candidate);
                return true;
            }
        }
        return false;
    }

    private void resetDemoData(AppUser demoUser, Instant now) {
        DemoDataResetter resetter = demoDataResetterProvider.getIfAvailable();
        if (resetter != null) {
            resetter.resetDemoUserData(demoUser.getId());
        }
        demoUser.markDemoReset(now);
    }
}
