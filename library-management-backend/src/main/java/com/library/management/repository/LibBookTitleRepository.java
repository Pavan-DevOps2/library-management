package com.library.management.repository;

import com.library.management.entity.LibBookTitle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LibBookTitleRepository extends JpaRepository<LibBookTitle, Long> {
    @Query("""
        SELECT t FROM LibBookTitle t
        WHERE t.active = true
          AND (:dept IS NULL OR LOWER(t.department) = LOWER(:dept))
          AND (:cat IS NULL OR t.category = :cat)
          AND (:q IS NULL OR LOWER(t.title) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(t.authors) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(t.isbn13, '')) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(t.subject, '')) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(t.callNumber, '')) LIKE LOWER(CONCAT('%', :q, '%')))
    """)
    Page<LibBookTitle> search(
        @Param("q") String q,
        @Param("dept") String department,
        @Param("cat") String category,
        Pageable pageable
    );
}
