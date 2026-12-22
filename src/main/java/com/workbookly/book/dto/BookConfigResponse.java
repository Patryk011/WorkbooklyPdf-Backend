package com.workbookly.book.dto;

import java.util.List;
import java.util.UUID;

public record BookConfigResponse(
        int version,
        BookConfig config,
        List<UnitFileRef> unitFiles,
        List<MediaFileRef> mediaFiles
) {
    public record UnitFileRef(int number, UUID unitId) {
    }

    public record MediaFileRef(String key, UUID mediaId) {
    }
}
