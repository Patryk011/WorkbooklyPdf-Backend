package com.workbookly.book.dto;

public record UnitProgress(
        int number,
        String title,
        int answered,
        int total
) {
}
