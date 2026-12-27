package com.library.management.repository;

import com.library.management.entity.LibUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LibUserRepository extends JpaRepository<LibUser, Long> {
    Optional<LibUser> findByUsernameIgnoreCase(String username);
    boolean existsByUsernameIgnoreCase(String username);

    @Query("""
        SELECT u FROM LibUser u
        WHERE (:roleCode IS NULL OR u.role.code = :roleCode)
          AND (:active IS NULL OR u.active = :active)
          AND (:q IS NULL OR LOWER(u.username) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :q, '%')))
    """)
    Page<LibUser> search(
        @Param("q") String q,
        @Param("roleCode") String roleCode,
        @Param("active") Boolean active,
        Pageable pageable
    );
}
