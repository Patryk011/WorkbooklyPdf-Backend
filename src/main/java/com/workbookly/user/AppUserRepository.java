package com.workbookly.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    Optional<AppUser> findFirstByRole(Role role);

    boolean existsByRole(Role role);

    List<AppUser> findAllByOrderByCreatedAtAsc();
}
