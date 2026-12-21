package com.workbookly.storage;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
@RequestMapping("/api/files")
public class FileController {

    private final SignedUrlService signedUrlService;
    private final FileStorage fileStorage;

    public FileController(SignedUrlService signedUrlService, FileStorage fileStorage) {
        this.signedUrlService = signedUrlService;
        this.fileStorage = fileStorage;
    }

    @GetMapping("/{token}")
    public ResponseEntity<Resource> serveSignedFile(@PathVariable String token) {
        String storageKey = signedUrlService.verifyAndExtractKey(token);
        FileStorage.StoredFile stored = fileStorage.load(storageKey);
        MediaType mediaType = MediaType.parseMediaType(stored.contentType());
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(stored.sizeBytes())
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(stored.resource());
    }
}
