package com.workbookly.book;

import com.workbookly.auth.AuthenticatedUser;
import com.workbookly.storage.dto.SignedUrlResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api")
@Tag(name = "books")
public class UnitMediaController {

    private final BookFileLinkService bookFileLinkService;

    public UnitMediaController(BookFileLinkService bookFileLinkService) {
        this.bookFileLinkService = bookFileLinkService;
    }

    @GetMapping("/units/{unitId}/pdf")
    @Operation(operationId = "getUnitPdf")
    public ResponseEntity<SignedUrlResponse> getUnitPdf(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID unitId
    ) {
        return ResponseEntity.ok(bookFileLinkService.signUnitPdf(currentUser, unitId));
    }

    @GetMapping("/media/{mediaId}")
    @Operation(operationId = "getMedia")
    public ResponseEntity<SignedUrlResponse> getMedia(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID mediaId
    ) {
        return ResponseEntity.ok(bookFileLinkService.signMedia(currentUser, mediaId));
    }
}
