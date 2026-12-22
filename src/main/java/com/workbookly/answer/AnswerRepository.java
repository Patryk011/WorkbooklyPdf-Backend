package com.workbookly.answer;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AnswerRepository extends JpaRepository<Answer, UUID> {

    record BookFieldPair(UUID bookId, String fieldId) {
    }

    List<Answer> findByUserIdAndBookIdOrderByFieldIdAsc(UUID userId, UUID bookId);

    List<Answer> findByUserIdAndBookIdAndFieldIdIn(UUID userId, UUID bookId, Collection<String> fieldIds);

    @Query("""
            SELECT new com.workbookly.answer.AnswerRepository$BookFieldPair(a.book.id, a.fieldId)
            FROM Answer a
            WHERE a.user.id = :userId AND a.book.id IN :bookIds AND TRIM(a.answerValue) <> ''
            """)
    List<BookFieldPair> findAnsweredBookFieldPairs(
            @Param("userId") UUID userId,
            @Param("bookIds") Collection<UUID> bookIds
    );

    @Query("""
            SELECT a.fieldId FROM Answer a
            WHERE a.user.id = :userId AND a.book.id = :bookId AND TRIM(a.answerValue) <> ''
            """)
    List<String> findAnsweredFieldIds(
            @Param("userId") UUID userId,
            @Param("bookId") UUID bookId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Answer a WHERE a.user.id = :userId AND a.book.id = :bookId")
    void deleteByUserIdAndBookId(@Param("userId") UUID userId, @Param("bookId") UUID bookId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Answer a WHERE a.user.id = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
