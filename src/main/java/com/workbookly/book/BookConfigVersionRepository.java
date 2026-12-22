package com.workbookly.book;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookConfigVersionRepository extends JpaRepository<BookConfigVersion, UUID> {

    Optional<BookConfigVersion> findByBookIdAndVersion(UUID bookId, int version);

    List<BookConfigVersion> findByBookIdOrderByVersionDesc(UUID bookId);

    @Query("""
            SELECT cv FROM BookConfigVersion cv
            JOIN FETCH cv.book b
            WHERE b.id IN :bookIds AND cv.version = b.activeConfigVersion
            """)
    List<BookConfigVersion> findActiveConfigsForBooks(@Param("bookIds") Collection<UUID> bookIds);
}
