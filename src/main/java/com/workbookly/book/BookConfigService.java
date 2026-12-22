package com.workbookly.book;

import com.workbookly.auth.AuthenticatedUser;
import com.workbookly.book.dto.BookConfig;
import com.workbookly.book.dto.BookConfigResponse;
import com.workbookly.book.dto.ConfigVersionDto;
import com.workbookly.book.dto.SaveBookConfigRequest;
import com.workbookly.common.ApiException;
import com.workbookly.common.ProblemCode;
import com.workbookly.user.AppUser;
import com.workbookly.user.AppUserRepository;
import com.workbookly.user.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class BookConfigService {

    private static final Logger log = LoggerFactory.getLogger(BookConfigService.class);

    private final BookService bookService;
    private final BookRepository bookRepository;
    private final BookUnitRepository unitRepository;
    private final BookMediaRepository mediaRepository;
    private final BookConfigVersionRepository configVersionRepository;
    private final AppUserRepository userRepository;
    private final BookConfigValidator configValidator;
    private final Clock clock;

    public BookConfigService(
            BookService bookService,
            BookRepository bookRepository,
            BookUnitRepository unitRepository,
            BookMediaRepository mediaRepository,
            BookConfigVersionRepository configVersionRepository,
            AppUserRepository userRepository,
            BookConfigValidator configValidator,
            Clock clock
    ) {
        this.bookService = bookService;
        this.bookRepository = bookRepository;
        this.unitRepository = unitRepository;
        this.mediaRepository = mediaRepository;
        this.configVersionRepository = configVersionRepository;
        this.userRepository = userRepository;
        this.configValidator = configValidator;
        this.clock = clock;
    }

    public BookConfigResponse getStrippedConfig(AuthenticatedUser currentUser, UUID bookId) {
        Book book = bookService.getOwnedBook(currentUser.id(), bookId);
        BookConfigVersion version = configVersionRepository
                .findByBookIdAndVersion(book.getId(), book.getActiveConfigVersion())
                .orElseThrow(() -> ApiException.notFound("Book config not found"));
        return buildResponse(book, version.getVersion(), version.getConfig().withoutFieldSecrets());
    }

    public BookConfigResponse getFullConfig(AuthenticatedUser currentUser, UUID bookId, Integer requestedVersion) {
        if (currentUser.role() == Role.DEMO) {
            throw ApiException.forbidden("Demo account cannot access full config editor");
        }
        Book book = bookService.getOwnedBook(currentUser.id(), bookId);
        int targetVersion = requestedVersion != null ? requestedVersion : book.getActiveConfigVersion();
        BookConfigVersion version = configVersionRepository
                .findByBookIdAndVersion(book.getId(), targetVersion)
                .orElseThrow(() -> ApiException.notFound("Book config version not found"));
        return buildResponse(book, version.getVersion(), version.getConfig());
    }

    public List<ConfigVersionDto> getVersions(AuthenticatedUser currentUser, UUID bookId) {
        if (currentUser.role() == Role.DEMO) {
            throw ApiException.forbidden("Demo account cannot access config history");
        }
        Book book = bookService.getOwnedBook(currentUser.id(), bookId);
        return configVersionRepository.findByBookIdOrderByVersionDesc(book.getId()).stream()
                .map(v -> new ConfigVersionDto(v.getVersion(), v.getCreatedAt()))
                .toList();
    }

    @Transactional
    public ConfigVersionDto saveConfig(
            AuthenticatedUser currentUser,
            UUID bookId,
            SaveBookConfigRequest request
    ) {
        if (currentUser.role() == Role.DEMO) {
            throw ApiException.forbidden("Demo account cannot edit book config");
        }
        Book book = bookService.getOwnedBook(currentUser.id(), bookId);
        if (request.baseVersion() != book.getActiveConfigVersion()) {
            throw ApiException.conflict(
                    ProblemCode.VERSION_CONFLICT,
                    "Book config was updated to version " + book.getActiveConfigVersion()
            );
        }
        BookConfig newConfig = request.config();
        configValidator.validate(newConfig);
        syncUnitAndMediaMetadata(book, newConfig);

        int nextVersion = book.getActiveConfigVersion() + 1;
        Instant now = Instant.now(clock);
        AppUser editor = userRepository.getReferenceById(currentUser.id());

        BookConfigVersion saved = configVersionRepository.save(
                new BookConfigVersion(UUID.randomUUID(), book, nextVersion, newConfig, now, editor)
        );
        book.advanceConfigVersion(nextVersion, newConfig.book().title(), newConfig.book().edition());
        bookRepository.save(book);

        log.atInfo()
                .addKeyValue("bookId", bookId)
                .addKeyValue("userId", currentUser.id())
                .addKeyValue("version", nextVersion)
                .log("Book config version saved");

        return new ConfigVersionDto(saved.getVersion(), saved.getCreatedAt());
    }

    private void syncUnitAndMediaMetadata(Book book, BookConfig newConfig) {
        Map<Integer, BookUnit> existingUnits = new HashMap<>();
        for (BookUnit unit : unitRepository.findByBookIdOrderByNumberAsc(book.getId())) {
            existingUnits.put(unit.getNumber(), unit);
        }
        if (newConfig.units().size() != existingUnits.size()) {
            throw ApiException.validation("Edited config cannot add or remove unit PDFs without re-uploading the book");
        }
        for (var configUnit : newConfig.units()) {
            BookUnit storedUnit = existingUnits.get(configUnit.number());
            if (storedUnit == null) {
                throw ApiException.validation("No uploaded PDF exists for unit number: " + configUnit.number());
            }
            storedUnit.updateMetadata(configUnit.title(), configUnit.pageFrom(), configUnit.pageTo());
        }

        Map<String, BookMedia> existingMedia = new HashMap<>();
        for (BookMedia media : mediaRepository.findByBookIdOrderByMediaKeyAsc(book.getId())) {
            existingMedia.put(media.getMediaKey(), media);
        }
        for (var configMedia : newConfig.media()) {
            BookMedia storedMedia = existingMedia.get(configMedia.id());
            if (storedMedia == null) {
                throw ApiException.validation("No uploaded media file exists for media id: " + configMedia.id());
            }
            storedMedia.updateMetadata(
                    MediaKind.valueOf(configMedia.type().toUpperCase(Locale.ROOT)),
                    configMedia.label()
            );
        }
    }

    private BookConfigResponse buildResponse(Book book, int version, BookConfig config) {
        List<BookConfigResponse.UnitFileRef> unitFiles = unitRepository
                .findByBookIdOrderByNumberAsc(book.getId())
                .stream()
                .map(u -> new BookConfigResponse.UnitFileRef(u.getNumber(), u.getId()))
                .toList();
        List<BookConfigResponse.MediaFileRef> mediaFiles = mediaRepository
                .findByBookIdOrderByMediaKeyAsc(book.getId())
                .stream()
                .map(m -> new BookConfigResponse.MediaFileRef(m.getMediaKey(), m.getId()))
                .toList();
        return new BookConfigResponse(version, config, unitFiles, mediaFiles);
    }
}
