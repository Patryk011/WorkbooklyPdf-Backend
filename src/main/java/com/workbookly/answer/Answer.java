package com.workbookly.answer;

import com.workbookly.book.Book;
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
@Table(name = "answer")
public class Answer {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @Column(name = "field_id", nullable = false, length = 128)
    private String fieldId;

    @Column(name = "answer_value", nullable = false, columnDefinition = "TEXT")
    private String answerValue;

    @Column(name = "is_correct")
    private Boolean isCorrect;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Answer() {
    }

    public Answer(
            UUID id,
            AppUser user,
            Book book,
            String fieldId,
            String answerValue,
            Boolean isCorrect,
            Instant updatedAt
    ) {
        this.id = Objects.requireNonNull(id);
        this.user = Objects.requireNonNull(user);
        this.book = Objects.requireNonNull(book);
        this.fieldId = Objects.requireNonNull(fieldId);
        this.answerValue = Objects.requireNonNull(answerValue);
        this.isCorrect = isCorrect;
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public void updateValue(String newValue, Instant now) {
        Objects.requireNonNull(newValue);
        Objects.requireNonNull(now);
        if (!Objects.equals(this.answerValue, newValue)) {
            this.answerValue = newValue;
            this.isCorrect = null;
            this.updatedAt = now;
        }
    }

    public void markChecked(boolean correct, Instant checkedAt) {
        this.isCorrect = correct;
        this.updatedAt = Objects.requireNonNull(checkedAt);
    }

    public UUID getId() {
        return id;
    }

    public AppUser getUser() {
        return user;
    }

    public Book getBook() {
        return book;
    }

    public String getFieldId() {
        return fieldId;
    }

    public String getAnswerValue() {
        return answerValue;
    }

    public Boolean getIsCorrect() {
        return isCorrect;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Answer that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
