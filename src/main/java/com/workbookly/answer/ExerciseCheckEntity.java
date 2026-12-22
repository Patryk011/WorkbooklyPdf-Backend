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
@Table(name = "exercise_check")
public class ExerciseCheckEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @Column(name = "exercise_id", nullable = false, length = 128)
    private String exerciseId;

    @Column(nullable = false)
    private int score;

    @Column(name = "max_score", nullable = false)
    private int maxScore;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

    protected ExerciseCheckEntity() {
    }

    public ExerciseCheckEntity(
            UUID id,
            AppUser user,
            Book book,
            String exerciseId,
            int score,
            int maxScore,
            Instant checkedAt
    ) {
        this.id = Objects.requireNonNull(id);
        this.user = Objects.requireNonNull(user);
        this.book = Objects.requireNonNull(book);
        this.exerciseId = Objects.requireNonNull(exerciseId);
        this.score = score;
        this.maxScore = maxScore;
        this.checkedAt = Objects.requireNonNull(checkedAt);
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

    public String getExerciseId() {
        return exerciseId;
    }

    public int getScore() {
        return score;
    }

    public int getMaxScore() {
        return maxScore;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ExerciseCheckEntity that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
