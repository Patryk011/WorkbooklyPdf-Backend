package com.workbookly.storage;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;

@ConfigurationProperties(prefix = "app.storage")
@Validated
public record StorageProperties(
        @NotNull Path rootDir,
        @NotNull Path backupsDir,
        Path demoBookDir,
        @Min(10) long pdfUrlTtlSeconds,
        @Min(60) long mediaUrlTtlSeconds
) {
}
