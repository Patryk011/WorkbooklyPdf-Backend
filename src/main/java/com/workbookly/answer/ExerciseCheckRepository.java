package com.workbookly.answer;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ExerciseCheckRepository extends JpaRepository<ExerciseCheckEntity, UUID> {

    List<ExerciseCheckEntity> findByUserIdAndBookIdAndExerciseIdOrderByCheckedAtDesc(
            UUID userId,
            UUID bookId,
            String exerciseId
    );

    List<ExerciseCheckEntity> findByUserIdAndBookIdAndExerciseIdInOrderByCheckedAtDesc(
            UUID userId,
            UUID bookId,
            Collection<String> exerciseIds
    );

    List<ExerciseCheckEntity> findByUserIdAndBookIdOrderByCheckedAtAsc(UUID userId, UUID bookId);

    boolean existsByUserIdAndBookIdAndExerciseId(UUID userId, UUID bookId, String exerciseId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ExerciseCheckEntity c WHERE c.user.id = :userId AND c.book.id = :bookId")
    void deleteByUserIdAndBookId(@Param("userId") UUID userId, @Param("bookId") UUID bookId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ExerciseCheckEntity c WHERE c.user.id = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
