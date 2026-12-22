package com.workbookly.book.dto;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public record BookSummary(
        UUID id,
        String title,
        @Nullable String edition,
        boolean demo,
        List<UnitProgress> units,
        int exerciseCount,
        @Nullable BookPosition lastPosition
) {
}
