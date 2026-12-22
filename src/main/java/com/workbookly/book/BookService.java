package com.workbookly.book;

import com.workbookly.auth.AuthenticatedUser;
import com.workbookly.book.dto.BookConfig;
import com.workbookly.book.dto.BookPosition;
import com.workbookly.book.dto.BookSummary;
import com.workbookly.book.dto.ConfigExercise;
import com.workbookly.book.dto.ConfigMedia;
import com.workbookly.book.dto.ConfigUnit;
import com.workbookly.book.dto.UnitProgress;
import com.workbookly.common.ApiException;
import com.workbookly.storage.FileStorage;
import com.workbookly.storage.PendingFileDeletion;
import com.workbookly.storage.PendingFileDeletionRepository;
import com.workbookly.user.AppUser;
import com.workbookly.user.AppUserRepository;
import com.workbookly.user.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class BookService {

    private static final Logger log = LoggerFactory.getLogger(BookService.class);

    private final BookRepository bookRepository;
    private final BookUnitRepository unitRepository;
    private final BookMediaRepository mediaRepository;
    private final BookConfigVersionRepository configVersionRepository;
    private final AppUserRepository userRepository;
    private final BookConfigValidator configValidator;
    private final FileStorage fileStorage;
    private final PendingFileDeletionRepository pendingDeletionRepository;
    private final ObjectProvider<BookAnswerSummaryPort> answerSummaryPortProvider;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public BookService(
            BookRepository bookRepository,
            BookUnitRepository unitRepository,
            BookMediaRepository mediaRepository,
            BookConfigVersionRepository configVersionRepository,
            AppUserRepository userRepository,
            BookConfigValidator configValidator,
            FileStorage fileStorage,
            PendingFileDeletionRepository pendingDeletionRepository,
            ObjectProvider<BookAnswerSummaryPort> answerSummaryPortProvider,
            JsonMapper jsonMapper,
            Clock clock
    ) {
        this.bookRepository = bookRepository;
        this.unitRepository = unitRepository;
        this.mediaRepository = mediaRepository;
        this.configVersionRepository = configVersionRepository;
        this.userRepository = userRepository;
        this.configValidator = configValidator;
        this.fileStorage = fileStorage;
        this.pendingDeletionRepository = pendingDeletionRepository;
        this.answerSummaryPortProvider = answerSummaryPortProvider;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public List<BookSummary> getBooks(AuthenticatedUser currentUser) {
        List<Book> books = bookRepository.findByOwnerIdOrderByCreatedAtDesc(currentUser.id());
        if (books.isEmpty()) {
            return List.of();
        }
        List<UUID> bookIds = books.stream().map(Book::getId).toList();
        Map<UUID, BookConfig> activeConfigs = new HashMap<>();
        for (BookConfigVersion cv : configVersionRepository.findActiveConfigsForBooks(bookIds)) {
            activeConfigs.put(cv.getBook().getId(), cv.getConfig());
        }
        BookAnswerSummaryPort summaryPort = answerSummaryPortProvider.getIfAvailable();
        Map<UUID, Set<String>> answeredByBook = summaryPort != null
                ? summaryPort.findAnsweredFieldIdsByBookIds(currentUser.id(), bookIds)
                : Map.of();

        return books.stream()
                .map(book -> toSummary(
                        book,
                        activeConfigs.get(book.getId()),
                        answeredByBook.getOrDefault(book.getId(), Set.of())
                ))
                .toList();
    }

    @Transactional
    public BookSummary createBook(
            AuthenticatedUser currentUser,
            MultipartFile configPart,
            List<MultipartFile> uploadedFiles
    ) {
        if (currentUser.role() == Role.DEMO) {
            throw ApiException.forbidden("Demo account cannot upload books");
        }
        if (configPart == null || configPart.isEmpty()) {
            throw ApiException.validation("Config file is required");
        }
        BookConfig config = parseConfig(readMultipartBytes(configPart));
        configValidator.validate(config);

        Map<String, byte[]> fileIndex = indexUploadedFiles(uploadedFiles);
        AppUser owner = userRepository.findById(currentUser.id())
                .orElseThrow(() -> ApiException.notFound("Owner not found"));
        boolean isDemo = Boolean.TRUE.equals(config.book().demo());
        return persistBookWithFiles(owner, config, fileIndex, isDemo);
    }

    @Transactional
    public BookSummary createBookFromDirectory(AppUser owner, Path sourceDir, boolean demo) {
        Path configPath = sourceDir.resolve("config.json");
        if (!Files.isRegularFile(configPath)) {
            throw ApiException.validation("config.json not found in directory");
        }
        byte[] configBytes;
        try {
            configBytes = Files.readAllBytes(configPath);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read config.json", ex);
        }
        BookConfig config = parseConfig(configBytes);
        configValidator.validate(config);

        Map<String, byte[]> fileIndex = indexDirectoryFiles(sourceDir);
        return persistBookWithFiles(owner, config, fileIndex, demo);
    }

    @Transactional
    public void deleteBook(AuthenticatedUser currentUser, UUID bookId) {
        if (currentUser.role() == Role.DEMO) {
            throw ApiException.forbidden("Demo account cannot delete books");
        }
        Book book = getOwnedBook(currentUser.id(), bookId);
        List<String> storageKeys = new ArrayList<>();
        storageKeys.addAll(unitRepository.findStorageKeysByBookId(book.getId()));
        storageKeys.addAll(mediaRepository.findStorageKeysByBookId(book.getId()));

        bookRepository.deleteByIdDirect(book.getId());

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteStorageKeysWithFallback(storageKeys);
                }
            });
        } else {
            deleteStorageKeysWithFallback(storageKeys);
        }
        log.atInfo()
                .addKeyValue("bookId", bookId)
                .addKeyValue("userId", currentUser.id())
                .log("Book deleted");
    }

    public List<UnitProgress> getBookProgress(AuthenticatedUser currentUser, UUID bookId) {
        Book book = getOwnedBook(currentUser.id(), bookId);
        BookConfig config = getActiveConfig(book);
        BookAnswerSummaryPort summaryPort = answerSummaryPortProvider.getIfAvailable();
        Set<String> answered = summaryPort != null
                ? summaryPort.findAnsweredFieldIds(currentUser.id(), book.getId())
                : Set.of();
        return computeUnitProgress(config, answered);
    }

    @Transactional
    public void saveBookPosition(AuthenticatedUser currentUser, UUID bookId, BookPosition position) {
        Book book = getOwnedBook(currentUser.id(), bookId);
        BookConfig config = getActiveConfig(book);
        boolean unitExists = config.units().stream()
                .anyMatch(unit -> unit.number().equals(position.unitNumber()));
        if (!unitExists) {
            throw ApiException.validation("Unit number does not exist in this book: " + position.unitNumber());
        }
        book.updatePosition(position.unitNumber(), position.page());
        bookRepository.save(book);
    }

    public Book getOwnedBook(UUID ownerId, UUID bookId) {
        return bookRepository.findByIdAndOwnerId(bookId, ownerId)
                .orElseThrow(() -> ApiException.notFound("Book not found"));
    }

    public BookConfig getActiveConfig(Book book) {
        return configVersionRepository.findByBookIdAndVersion(book.getId(), book.getActiveConfigVersion())
                .map(BookConfigVersion::getConfig)
                .orElseThrow(() -> ApiException.notFound("Active book config not found"));
    }

    private BookSummary persistBookWithFiles(
            AppUser owner,
            BookConfig config,
            Map<String, byte[]> fileIndex,
            boolean isDemo
    ) {
        UUID bookId = UUID.randomUUID();
        Instant now = Instant.now(clock);
        Book book = new Book(bookId, owner, config.book().title(), config.book().edition(), isDemo, now);
        List<String> storedKeys = new ArrayList<>();

        try {
            List<BookUnit> units = new ArrayList<>();
            for (ConfigUnit configUnit : config.units()) {
                byte[] pdfBytes = resolveFileBytes(fileIndex, configUnit.file());
                String safeName = extractBaseName(configUnit.file());
                String storageKey = "users/" + owner.getId() + "/books/" + bookId + "/units/" + safeName;
                fileStorage.store(storageKey, new ByteArrayInputStream(pdfBytes));
                storedKeys.add(storageKey);
                units.add(new BookUnit(
                        UUID.randomUUID(),
                        book,
                        configUnit.number(),
                        configUnit.title(),
                        configUnit.pageFrom(),
                        configUnit.pageTo(),
                        storageKey,
                        pdfBytes.length,
                        sha256Hex(pdfBytes)
                ));
            }

            List<BookMedia> mediaItems = new ArrayList<>();
            for (ConfigMedia configMedia : config.media()) {
                byte[] mediaBytes = resolveFileBytes(fileIndex, configMedia.file());
                String safeName = extractBaseName(configMedia.file());
                String storageKey = "users/" + owner.getId() + "/books/" + bookId + "/media/" + safeName;
                fileStorage.store(storageKey, new ByteArrayInputStream(mediaBytes));
                storedKeys.add(storageKey);
                mediaItems.add(new BookMedia(
                        UUID.randomUUID(),
                        book,
                        configMedia.id(),
                        MediaKind.valueOf(configMedia.type().toUpperCase(Locale.ROOT)),
                        configMedia.label(),
                        storageKey,
                        mediaBytes.length,
                        null
                ));
            }

            bookRepository.save(book);
            unitRepository.saveAll(units);
            mediaRepository.saveAll(mediaItems);
            configVersionRepository.save(new BookConfigVersion(UUID.randomUUID(), book, 1, config, now, owner));

            log.atInfo()
                    .addKeyValue("bookId", bookId)
                    .addKeyValue("userId", owner.getId())
                    .addKeyValue("unitCount", units.size())
                    .addKeyValue("mediaCount", mediaItems.size())
                    .log("Book created");

            return toSummary(book, config, Set.of());
        } catch (RuntimeException ex) {
            for (String key : storedKeys) {
                try {
                    fileStorage.deleteIfExists(key);
                } catch (RuntimeException cleanupEx) {
                    log.atWarn().addKeyValue("storageKey", key).setCause(cleanupEx).log("Failed rollback file cleanup");
                }
            }
            throw ex;
        }
    }

    private void deleteStorageKeysWithFallback(List<String> storageKeys) {
        Instant now = Instant.now(clock);
        for (String key : storageKeys) {
            try {
                fileStorage.deleteIfExists(key);
            } catch (RuntimeException ex) {
                log.atWarn().addKeyValue("storageKey", key).setCause(ex).log("Deferred failed file deletion");
                pendingDeletionRepository.save(new PendingFileDeletion(UUID.randomUUID(), key, ex.getMessage(), now));
            }
        }
    }

    private BookSummary toSummary(Book book, BookConfig config, Set<String> answeredFieldIds) {
        List<UnitProgress> unitProgress = config != null
                ? computeUnitProgress(config, answeredFieldIds)
                : List.of();
        int exerciseCount = config != null
                ? config.units().stream().mapToInt(u -> u.exercises().size()).sum()
                : 0;
        return new BookSummary(
                book.getId(),
                book.getTitle(),
                book.getEdition(),
                book.isDemo(),
                unitProgress,
                exerciseCount,
                book.toBookPosition()
        );
    }

    private List<UnitProgress> computeUnitProgress(BookConfig config, Set<String> answeredFieldIds) {
        List<UnitProgress> result = new ArrayList<>(config.units().size());
        for (ConfigUnit unit : config.units()) {
            int total = 0;
            int answered = 0;
            for (ConfigExercise exercise : unit.exercises()) {
                for (var field : exercise.fields()) {
                    total++;
                    if (answeredFieldIds.contains(field.id())) {
                        answered++;
                    }
                }
            }
            result.add(new UnitProgress(unit.number(), unit.title(), answered, total));
        }
        return result;
    }

    private BookConfig parseConfig(byte[] bytes) {
        try {
            return jsonMapper.readValue(bytes, BookConfig.class);
        } catch (RuntimeException ex) {
            throw ApiException.validation("Invalid config.json format");
        }
    }

    private Map<String, byte[]> indexUploadedFiles(List<MultipartFile> uploadedFiles) {
        if (uploadedFiles == null || uploadedFiles.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, byte[]> index = new HashMap<>();
        for (MultipartFile file : uploadedFiles) {
            String original = file.getOriginalFilename();
            if (original == null || original.isBlank()) {
                continue;
            }
            byte[] bytes = readMultipartBytes(file);
            String normalized = original.replace('\\', '/');
            index.put(normalized, bytes);
            index.putIfAbsent(extractBaseName(normalized), bytes);
        }
        return index;
    }

    private Map<String, byte[]> indexDirectoryFiles(Path sourceDir) {
        Map<String, byte[]> index = new HashMap<>();
        try (var stream = Files.walk(sourceDir)) {
            stream.filter(Files::isRegularFile).forEach(path -> {
                String relative = sourceDir.relativize(path).toString().replace('\\', '/');
                if ("config.json".equals(relative)) {
                    return;
                }
                try {
                    byte[] bytes = Files.readAllBytes(path);
                    index.put(relative, bytes);
                    index.putIfAbsent(path.getFileName().toString(), bytes);
                } catch (IOException ex) {
                    throw new IllegalStateException("Failed reading file: " + path, ex);
                }
            });
        } catch (IOException ex) {
            throw new IllegalStateException("Failed walking directory: " + sourceDir, ex);
        }
        return index;
    }

    private byte[] resolveFileBytes(Map<String, byte[]> fileIndex, String declaredPath) {
        String normalized = declaredPath.replace('\\', '/');
        byte[] direct = fileIndex.get(normalized);
        if (direct != null) {
            return direct;
        }
        String baseName = extractBaseName(normalized);
        byte[] byBaseName = fileIndex.get(baseName);
        if (byBaseName != null) {
            return byBaseName;
        }
        throw ApiException.validation("Missing uploaded file referenced in config: " + declaredPath);
    }

    private String extractBaseName(String path) {
        String normalized = path.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String name = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        if (name.isBlank() || name.contains("..")) {
            throw ApiException.validation("Invalid file name in config: " + path);
        }
        return name;
    }

    private byte[] readMultipartBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw ApiException.validation("Unable to read uploaded file: " + file.getOriginalFilename());
        }
    }

    private String sha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
