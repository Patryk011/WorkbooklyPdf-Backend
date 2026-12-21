package com.workbookly.book;

import com.workbookly.book.dto.BookConfig;
import com.workbookly.book.dto.ConfigExercise;
import com.workbookly.book.dto.ConfigField;
import com.workbookly.book.dto.ConfigMedia;
import com.workbookly.book.dto.ConfigUnit;
import com.workbookly.book.dto.FieldType;
import com.workbookly.common.ApiException;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
public class BookConfigValidator {

    private static final int SUPPORTED_SCHEMA_VERSION = 1;

    public void validate(BookConfig config) {
        if (config == null) {
            throw ApiException.validation("Book config is required");
        }
        if (config.schemaVersion() == null || config.schemaVersion() != SUPPORTED_SCHEMA_VERSION) {
            throw ApiException.validation("Unsupported schemaVersion: must be 1");
        }
        if (config.book() == null || config.book().title() == null || config.book().title().isBlank()) {
            throw ApiException.validation("Book title is required");
        }
        if (config.units() == null || config.units().isEmpty()) {
            throw ApiException.validation("At least one unit is required");
        }

        Set<String> mediaIds = validateMedia(config);
        validateUnits(config, mediaIds);
    }

    private Set<String> validateMedia(BookConfig config) {
        Set<String> mediaIds = new HashSet<>();
        if (config.media() == null) {
            return mediaIds;
        }
        for (ConfigMedia media : config.media()) {
            if (media.id() == null || media.id().isBlank()) {
                throw ApiException.validation("Media id is required");
            }
            if (!mediaIds.add(media.id())) {
                throw ApiException.validation("Duplicate media id: " + media.id());
            }
            if (!"audio".equals(media.type()) && !"video".equals(media.type())) {
                throw ApiException.validation("Invalid media type for " + media.id());
            }
            if (media.file() == null || media.file().isBlank()) {
                throw ApiException.validation("Media file is required for " + media.id());
            }
        }
        return mediaIds;
    }

    private void validateUnits(BookConfig config, Set<String> mediaIds) {
        Set<Integer> unitNumbers = new HashSet<>();
        Set<String> exerciseIds = new HashSet<>();
        Set<String> fieldIds = new HashSet<>();

        for (ConfigUnit unit : config.units()) {
            if (unit.number() == null || unit.number() < 1) {
                throw ApiException.validation("Unit number must be >= 1");
            }
            if (!unitNumbers.add(unit.number())) {
                throw ApiException.validation("Duplicate unit number: " + unit.number());
            }
            if (unit.pageFrom() == null || unit.pageTo() == null || unit.pageTo() < unit.pageFrom()) {
                throw ApiException.validation("Invalid page range in unit " + unit.number());
            }
            if (unit.exercises() == null) {
                throw ApiException.validation("Unit exercises list is required");
            }
            for (ConfigExercise exercise : unit.exercises()) {
                validateExercise(exercise, mediaIds, exerciseIds, fieldIds);
            }
        }
    }

    private void validateExercise(
            ConfigExercise exercise,
            Set<String> mediaIds,
            Set<String> exerciseIds,
            Set<String> fieldIds
    ) {
        if (exercise.id() == null || exercise.id().isBlank()) {
            throw ApiException.validation("Exercise id is required");
        }
        if (!exerciseIds.add(exercise.id())) {
            throw ApiException.validation("Duplicate exercise id: " + exercise.id());
        }
        if (exercise.y() != null && (exercise.y() < 0.0 || exercise.y() > 1.0)) {
            throw ApiException.validation("Exercise y must be between 0 and 1");
        }
        if (exercise.mediaIds() != null) {
            for (String mediaId : exercise.mediaIds()) {
                if (!mediaIds.contains(mediaId)) {
                    throw ApiException.validation("Unknown mediaId referenced in exercise " + exercise.id() + ": " + mediaId);
                }
            }
        }
        if (exercise.fields() == null) {
            throw ApiException.validation("Exercise fields list is required");
        }
        for (ConfigField field : exercise.fields()) {
            validateField(field, fieldIds);
        }
    }

    private void validateField(ConfigField field, Set<String> fieldIds) {
        if (field.id() == null || field.id().isBlank()) {
            throw ApiException.validation("Field id is required");
        }
        if (!fieldIds.add(field.id())) {
            throw ApiException.validation("Duplicate field id: " + field.id());
        }
        if (field.type() == null || field.box() == null) {
            throw ApiException.validation("Field type and box are required for " + field.id());
        }
        if (field.type() == FieldType.CHOICE && (field.options() == null || field.options().isEmpty())) {
            throw ApiException.validation("Choice field requires options: " + field.id());
        }
    }
}
