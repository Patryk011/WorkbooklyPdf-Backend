package com.workbookly.auth;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface UserSessionRepository extends JpaRepository<UserSession, String> {

    @EntityGraph(attributePaths = "user")
    Optional<UserSession> findWithUserById(String id);

    void deleteByUserId(UUID userId);

    void deleteByExpiresAtBefore(Instant threshold);
}
