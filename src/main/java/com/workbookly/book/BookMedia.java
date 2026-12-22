package com.workbookly.book;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "book_media")
public class BookMedia {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @Column(name = "media_key", nullable = false, length = 128)
    private String mediaKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private MediaKind type;

    @Column(nullable = false, length = 255)
    private String label;

    @Column(name = "storage_key", nullable = false, length = 512)
    private String storageKey;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "duration_sec")
    private Integer durationSec;

    protected BookMedia() {
    }

    public BookMedia(
            UUID id,
            Book book,
            String mediaKey,
            MediaKind type,
            String label,
            String storageKey,
            long sizeBytes,
            Integer durationSec
    ) {
        this.id = Objects.requireNonNull(id);
        this.book = Objects.requireNonNull(book);
        this.mediaKey = Objects.requireNonNull(mediaKey);
        this.type = Objects.requireNonNull(type);
        this.label = Objects.requireNonNull(label);
        this.storageKey = Objects.requireNonNull(storageKey);
        this.sizeBytes = sizeBytes;
        this.durationSec = durationSec;
    }

    public UUID getId() {
        return id;
    }

    public Book getBook() {
        return book;
    }

    public String getMediaKey() {
        return mediaKey;
    }

    public MediaKind getType() {
        return type;
    }

    public String getLabel() {
        return label;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public Integer getDurationSec() {
        return durationSec;
    }

    public void updateMetadata(MediaKind type, String label) {
        this.type = Objects.requireNonNull(type);
        this.label = Objects.requireNonNull(label);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof BookMedia that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
