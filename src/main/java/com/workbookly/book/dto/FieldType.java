package com.workbookly.book.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

public enum FieldType {
    TEXT("text"),
    CHOICE("choice"),
    ALTERNATIVE("alternative"),
    MATCH("match"),
    OPEN("open");

    private final String value;

    FieldType(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }

    @JsonCreator
    public static FieldType fromValue(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Field type cannot be null");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (FieldType type : values()) {
            if (type.value.equals(normalized)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown field type: " + raw);
    }
}
