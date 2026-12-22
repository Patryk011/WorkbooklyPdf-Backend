package com.workbookly.auth;

import com.workbookly.auth.dto.LoginRequest;
import com.workbookly.auth.dto.LoginResponse;
import com.workbookly.auth.dto.VerifyTotpRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.InetAddress;
import java.net.UnknownHostException;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "auth")
public class AuthController {

    private final AuthService authService;
    private final SessionService sessionService;

    public AuthController(AuthService authService, SessionService sessionService) {
        this.authService = authService;
        this.sessionService = sessionService;
    }

    @PostMapping("/login")
    @Operation(operationId = "login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthService.LoginOutcome outcome = authService.login(
                request,
                resolveClientIp(httpRequest),
                extractSessionCookie(httpRequest)
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, outcome.sessionCookie().toString())
                .body(new LoginResponse(outcome.totpRequired()));
    }

    @PostMapping("/totp")
    @Operation(operationId = "verifyTotp")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> verifyTotp(
            @Valid @RequestBody VerifyTotpRequest request,
            @AuthenticationPrincipal AuthenticatedUser pendingUser,
            HttpServletRequest httpRequest
    ) {
        ResponseCookie cookie = authService.verifyTotp(request, pendingUser, resolveClientIp(httpRequest));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .build();
    }

    @PostMapping("/demo")
    @Operation(operationId = "loginDemo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> loginDemo(HttpServletRequest httpRequest) {
        ResponseCookie cookie = authService.loginDemo(extractSessionCookie(httpRequest));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .build();
    }

    @PostMapping("/logout")
    @Operation(operationId = "logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest) {
        ResponseCookie cookie = authService.logout(extractSessionCookie(httpRequest));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .build();
    }

    private String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (isTrustedProxy(remoteAddr)) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String[] parts = forwarded.split(",");
                String rightmost = parts[parts.length - 1].trim();
                if (!rightmost.isEmpty()) {
                    return rightmost;
                }
            }
        }
        return remoteAddr;
    }

    private boolean isTrustedProxy(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return false;
        }
        try {
            InetAddress addr = InetAddress.getByName(remoteAddr);
            return addr.isLoopbackAddress() || addr.isSiteLocalAddress();
        } catch (UnknownHostException ex) {
            return false;
        }
    }

    private String extractSessionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String name = sessionService.cookieName();
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
