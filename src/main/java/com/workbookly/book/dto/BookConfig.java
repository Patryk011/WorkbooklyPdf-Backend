package com.workbookly.book.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record BookConfig(
        @NotNull @Schema(minimum = "1", maximum = "1") Integer schemaVersion,
        @NotNull @Valid BookMeta book,
        @NotNull List<@Valid ConfigMedia> media,
        @NotEmpty List<@Valid ConfigUnit> units
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record BookMeta(
            @NotBlank String title,
            String edition,
            Boolean demo
    ) {
    }

    public BookConfig withoutFieldSecrets() {
        List<ConfigUnit> strippedUnits = units.stream()
                .map(ConfigUnit::withoutFieldSecrets)
                .toList();
        return new BookConfig(schemaVersion, book, media, strippedUnits);
    }
}
