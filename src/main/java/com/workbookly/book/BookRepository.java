package com.workbookly.book;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookRepository extends JpaRepository<Book, UUID> {

    List<Book> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    Optional<Book> findByIdAndOwnerId(UUID id, UUID ownerId);

    boolean existsByOwnerId(UUID ownerId);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Book b SET b.lastUnitNumber = NULL, b.lastPage = NULL WHERE b.owner.id = :ownerId")
    void clearPositionsByOwnerId(@Param("ownerId") UUID ownerId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Book b WHERE b.id = :bookId")
    void deleteByIdDirect(@Param("bookId") UUID bookId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Book b WHERE b.owner.id = :ownerId")
    void deleteByOwnerIdDirect(@Param("ownerId") UUID ownerId);
}
