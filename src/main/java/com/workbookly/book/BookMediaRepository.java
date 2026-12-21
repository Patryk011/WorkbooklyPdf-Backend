package com.workbookly.book;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookMediaRepository extends JpaRepository<BookMedia, UUID> {

    List<BookMedia> findByBookIdOrderByMediaKeyAsc(UUID bookId);

    @Query("SELECT m FROM BookMedia m WHERE m.id = :mediaId AND m.book.owner.id = :ownerId")
    Optional<BookMedia> findByIdAndOwnerId(@Param("mediaId") UUID mediaId, @Param("ownerId") UUID ownerId);

    @Query("SELECT m.storageKey FROM BookMedia m WHERE m.book.id = :bookId")
    List<String> findStorageKeysByBookId(@Param("bookId") UUID bookId);
}
