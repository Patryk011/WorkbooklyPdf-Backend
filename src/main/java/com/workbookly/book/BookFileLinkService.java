package com.workbookly.book;

import com.workbookly.auth.AuthenticatedUser;
import com.workbookly.common.ApiException;
import com.workbookly.storage.SignedUrlService;
import com.workbookly.storage.StorageProperties;
import com.workbookly.storage.dto.SignedUrlResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class BookFileLinkService {

    private final BookUnitRepository unitRepository;
    private final BookMediaRepository mediaRepository;
    private final SignedUrlService signedUrlService;
    private final StorageProperties storageProperties;

    public BookFileLinkService(
            BookUnitRepository unitRepository,
            BookMediaRepository mediaRepository,
            SignedUrlService signedUrlService,
            StorageProperties storageProperties
    ) {
        this.unitRepository = unitRepository;
        this.mediaRepository = mediaRepository;
        this.signedUrlService = signedUrlService;
        this.storageProperties = storageProperties;
    }

    public SignedUrlResponse signUnitPdf(AuthenticatedUser currentUser, UUID unitId) {
        BookUnit unit = unitRepository.findByIdAndOwnerId(unitId, currentUser.id())
                .orElseThrow(() -> ApiException.notFound("Unit not found"));
        return signedUrlService.sign(
                unit.getStorageKey(),
                Duration.ofSeconds(storageProperties.pdfUrlTtlSeconds())
        );
    }

    public SignedUrlResponse signMedia(AuthenticatedUser currentUser, UUID mediaId) {
        BookMedia media = mediaRepository.findByIdAndOwnerId(mediaId, currentUser.id())
                .orElseThrow(() -> ApiException.notFound("Media not found"));
        return signedUrlService.sign(
                media.getStorageKey(),
                Duration.ofSeconds(storageProperties.mediaUrlTtlSeconds())
        );
    }
}
