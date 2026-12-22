package com.workbookly.book;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookUnitRepository extends JpaRepository<BookUnit, UUID> {

    List<BookUnit> findByBookIdOrderByNumberAsc(UUID bookId);

    @Query("SELECT u FROM BookUnit u WHERE u.id = :unitId AND u.book.owner.id = :ownerId")
    Optional<BookUnit> findByIdAndOwnerId(@Param("unitId") UUID unitId, @Param("ownerId") UUID ownerId);

    @Query("SELECT u.storageKey FROM BookUnit u WHERE u.book.id = :bookId")
    List<String> findStorageKeysByBookId(@Param("bookId") UUID bookId);
}
