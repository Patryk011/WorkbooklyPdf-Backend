package com.workbookly.auth;

import com.workbookly.auth.dto.ConfirmTotpRequest;
import com.workbookly.auth.dto.MeResponse;
import com.workbookly.auth.dto.RecoveryCodesResponse;
import com.workbookly.auth.dto.TotpSetupResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
@Tag(name = "me")
public class MeController {

    private final AuthService authService;

    public MeController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping
    @Operation(operationId = "getMe")
    public ResponseEntity<MeResponse> getMe(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(MeResponse.from(currentUser));
    }

    @PostMapping("/totp/setup")
    @Operation(operationId = "setupTotp")
    public ResponseEntity<TotpSetupResponse> setupTotp(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(authService.setupTotp(currentUser));
    }

    @PostMapping("/totp/confirm")
    @Operation(operationId = "confirmTotp")
    public ResponseEntity<RecoveryCodesResponse> confirmTotp(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Valid @RequestBody ConfirmTotpRequest request
    ) {
        return ResponseEntity.ok(authService.confirmTotp(currentUser, request));
    }
}
