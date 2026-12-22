package com.workbookly.storage;

import com.workbookly.common.ApiException;
import com.workbookly.common.ProblemCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("LocalDiskStorage")
class LocalDiskStorageTest {

    @TempDir
    Path tempDir;

    private LocalDiskStorage storage;

    @BeforeEach
    void setUp() {
        StorageProperties props = new StorageProperties(
                tempDir.resolve("books"),
                tempDir.resolve("backups"),
                null,
                60,
                7200
        );
        storage = new LocalDiskStorage(props);
    }

    @Test
    @DisplayName("Should store, load with detected content type, and delete file")
    void shouldStoreLoadAndDeleteFile() throws IOException {
        byte[] pdfBytes = "%PDF-1.4 sample content".getBytes(StandardCharsets.UTF_8);
        String key = "users/u1/books/b1/units/unit-01.pdf";

        storage.store(key, new ByteArrayInputStream(pdfBytes));

        assertThat(storage.exists(key)).isTrue();
        FileStorage.StoredFile loaded = storage.load(key);
        assertThat(loaded.sizeBytes()).isEqualTo(pdfBytes.length);
        assertThat(loaded.contentType()).isEqualTo("application/pdf");
        assertThat(loaded.resource().getContentAsByteArray()).isEqualTo(pdfBytes);

        assertThat(storage.deleteIfExists(key)).isTrue();
        assertThat(storage.exists(key)).isFalse();
    }

    @Test
    @DisplayName("Should reject path traversal keys")
    void shouldRejectPathTraversal() {
        assertThatThrownBy(() -> storage.store("../escape.pdf", new ByteArrayInputStream(new byte[]{1})))
                .isInstanceOf(ApiException.class)
                .extracting("code")
                .isEqualTo(ProblemCode.VALIDATION);
    }
}
