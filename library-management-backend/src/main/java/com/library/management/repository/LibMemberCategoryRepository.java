package com.library.management.repository;

import com.library.management.entity.LibMemberCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LibMemberCategoryRepository extends JpaRepository<LibMemberCategory, Long> {
    Optional<LibMemberCategory> findByCodeIgnoreCase(String code);
}
