package com.workbookly.book;

import com.workbookly.book.dto.BookConfig;
import com.workbookly.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "book_config")
public class BookConfigVersion {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @Column(nullable = false)
    private int version;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private BookConfig config;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private AppUser createdBy;

    protected BookConfigVersion() {
    }

    public BookConfigVersion(
            UUID id,
            Book book,
            int version,
            BookConfig config,
            Instant createdAt,
            AppUser createdBy
    ) {
        this.id = Objects.requireNonNull(id);
        this.book = Objects.requireNonNull(book);
        this.version = version;
        this.config = Objects.requireNonNull(config);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.createdBy = createdBy;
    }

    public UUID getId() {
        return id;
    }

    public Book getBook() {
        return book;
    }

    public int getVersion() {
        return version;
    }

    public BookConfig getConfig() {
        return config;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public AppUser getCreatedBy() {
        return createdBy;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof BookConfigVersion that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
