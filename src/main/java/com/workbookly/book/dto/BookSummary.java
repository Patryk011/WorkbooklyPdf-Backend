package com.workbookly.book.dto;

import java.util.List;
import java.util.UUID;

public record BookSummary(
        UUID id,
        String title,
        String edition,
        boolean demo,
        List<UnitProgress> units,
        int exerciseCount,
        BookPosition lastPosition
) {
}
