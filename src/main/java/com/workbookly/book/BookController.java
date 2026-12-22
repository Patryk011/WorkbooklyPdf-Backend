package com.workbookly.book;

import com.workbookly.auth.AuthenticatedUser;
import com.workbookly.book.dto.BookConfigResponse;
import com.workbookly.book.dto.BookPosition;
import com.workbookly.book.dto.BookSummary;
import com.workbookly.book.dto.ConfigVersionDto;
import com.workbookly.book.dto.SaveBookConfigRequest;
import com.workbookly.book.dto.UnitProgress;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/books")
@Tag(name = "books")
public class BookController {

    private final BookService bookService;
    private final BookConfigService bookConfigService;

    public BookController(BookService bookService, BookConfigService bookConfigService) {
        this.bookService = bookService;
        this.bookConfigService = bookConfigService;
    }

    @GetMapping
    @Operation(operationId = "getBooks")
    public ResponseEntity<List<BookSummary>> getBooks(
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(bookService.getBooks(currentUser));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(operationId = "createBook")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<BookSummary> createBook(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestPart("config") MultipartFile config,
            @RequestPart("files") List<MultipartFile> files
    ) {
        BookSummary created = bookService.createBook(currentUser, config, files);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @DeleteMapping("/{bookId}")
    @Operation(operationId = "deleteBook")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteBook(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId
    ) {
        bookService.deleteBook(currentUser, bookId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{bookId}/config")
    @Operation(operationId = "getBookConfig")
    public ResponseEntity<BookConfigResponse> getBookConfig(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId
    ) {
        return ResponseEntity.ok(bookConfigService.getStrippedConfig(currentUser, bookId));
    }

    @PutMapping("/{bookId}/config")
    @Operation(operationId = "saveBookConfig")
    public ResponseEntity<ConfigVersionDto> saveBookConfig(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId,
            @Valid @RequestBody SaveBookConfigRequest request
    ) {
        return ResponseEntity.ok(bookConfigService.saveConfig(currentUser, bookId, request));
    }

    @GetMapping("/{bookId}/config/full")
    @Operation(operationId = "getFullBookConfig")
    public ResponseEntity<BookConfigResponse> getFullBookConfig(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId,
            @RequestParam(value = "version", required = false) Integer version
    ) {
        return ResponseEntity.ok(bookConfigService.getFullConfig(currentUser, bookId, version));
    }

    @GetMapping("/{bookId}/config/versions")
    @Operation(operationId = "getConfigVersions")
    public ResponseEntity<List<ConfigVersionDto>> getConfigVersions(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId
    ) {
        return ResponseEntity.ok(bookConfigService.getVersions(currentUser, bookId));
    }

    @GetMapping("/{bookId}/progress")
    @Operation(operationId = "getBookProgress")
    public ResponseEntity<List<UnitProgress>> getBookProgress(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId
    ) {
        return ResponseEntity.ok(bookService.getBookProgress(currentUser, bookId));
    }

    @PutMapping("/{bookId}/position")
    @Operation(operationId = "saveBookPosition")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> saveBookPosition(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId,
            @Valid @RequestBody BookPosition position
    ) {
        bookService.saveBookPosition(currentUser, bookId, position);
        return ResponseEntity.noContent().build();
    }
}
