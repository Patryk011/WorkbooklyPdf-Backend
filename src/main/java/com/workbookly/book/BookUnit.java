package com.workbookly.book;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "book_unit")
public class BookUnit {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @Column(nullable = false)
    private int number;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(name = "page_from", nullable = false)
    private int pageFrom;

    @Column(name = "page_to", nullable = false)
    private int pageTo;

    @Column(name = "storage_key", nullable = false, length = 512)
    private String storageKey;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(nullable = false, length = 64)
    private String sha256;

    protected BookUnit() {
    }

    public BookUnit(
            UUID id,
            Book book,
            int number,
            String title,
            int pageFrom,
            int pageTo,
            String storageKey,
            long sizeBytes,
            String sha256
    ) {
        this.id = Objects.requireNonNull(id);
        this.book = Objects.requireNonNull(book);
        this.number = number;
        this.title = Objects.requireNonNull(title);
        this.pageFrom = pageFrom;
        this.pageTo = pageTo;
        this.storageKey = Objects.requireNonNull(storageKey);
        this.sizeBytes = sizeBytes;
        this.sha256 = Objects.requireNonNull(sha256);
    }

    public UUID getId() {
        return id;
    }

    public Book getBook() {
        return book;
    }

    public int getNumber() {
        return number;
    }

    public String getTitle() {
        return title;
    }

    public int getPageFrom() {
        return pageFrom;
    }

    public int getPageTo() {
        return pageTo;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public void updateMetadata(String title, int pageFrom, int pageTo) {
        this.title = Objects.requireNonNull(title);
        this.pageFrom = pageFrom;
        this.pageTo = pageTo;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof BookUnit that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
