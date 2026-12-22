package com.workbookly.book;

import com.workbookly.book.dto.BookPosition;
import com.workbookly.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "book")
public class Book {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private AppUser owner;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(length = 128)
    private String edition;

    @Column(nullable = false)
    private boolean demo;

    @Column(name = "active_config_version", nullable = false)
    private int activeConfigVersion;

    @Column(name = "last_unit_number")
    private Integer lastUnitNumber;

    @Column(name = "last_page")
    private Integer lastPage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Book() {
    }

    public Book(
            UUID id,
            AppUser owner,
            String title,
            String edition,
            boolean demo,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id);
        this.owner = Objects.requireNonNull(owner);
        this.title = Objects.requireNonNull(title);
        this.edition = edition;
        this.demo = demo;
        this.activeConfigVersion = 1;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public void updatePosition(int unitNumber, int page) {
        this.lastUnitNumber = unitNumber;
        this.lastPage = page;
    }

    public void clearPosition() {
        this.lastUnitNumber = null;
        this.lastPage = null;
    }

    public void advanceConfigVersion(int newVersion, String title, String edition) {
        this.activeConfigVersion = newVersion;
        this.title = Objects.requireNonNull(title);
        this.edition = edition;
    }

    public BookPosition toBookPosition() {
        if (lastUnitNumber == null || lastPage == null) {
            return null;
        }
        return new BookPosition(lastUnitNumber, lastPage);
    }

    public UUID getId() {
        return id;
    }

    public AppUser getOwner() {
        return owner;
    }

    public String getTitle() {
        return title;
    }

    public String getEdition() {
        return edition;
    }

    public boolean isDemo() {
        return demo;
    }

    public int getActiveConfigVersion() {
        return activeConfigVersion;
    }

    public Integer getLastUnitNumber() {
        return lastUnitNumber;
    }

    public Integer getLastPage() {
        return lastPage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Book that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "Book{id=" + id + ", title='" + title + "'}";
    }
}
