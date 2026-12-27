package com.library.management.repository;

import com.library.management.entity.LibBookCopy;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LibBookCopyRepository extends JpaRepository<LibBookCopy, Long> {
    Optional<LibBookCopy> findByBarcodeIgnoreCase(String barcode);
    Optional<LibBookCopy> findByAccessionNoIgnoreCase(String accessionNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM LibBookCopy c WHERE UPPER(c.barcode) = UPPER(:code) OR UPPER(c.accessionNo) = UPPER(:code)")
    Optional<LibBookCopy> findByBarcodeOrAccessionForUpdate(@Param("code") String code);

    List<LibBookCopy> findByTitleIdOrderByAccessionNoAsc(Long titleId);

    @Query("""
        SELECT c.title.id, c.status, COUNT(c)
        FROM LibBookCopy c
        WHERE c.title.id IN :titleIds
        GROUP BY c.title.id, c.status
    """)
    List<Object[]> countStatusByTitleIds(@Param("titleIds") List<Long> titleIds);

    long countByStatus(String status);
    List<LibBookCopy> findByStatus(String status);

    @Query("""
        SELECT c FROM LibBookCopy c
        WHERE (:status IS NULL OR c.status = :status)
          AND (:circulationType IS NULL OR c.circulationType = :circulationType)
          AND (:q IS NULL OR LOWER(c.accessionNo) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(c.barcode) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(c.title.title) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(c.title.authors) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(c.title.isbn13, '')) LIKE LOWER(CONCAT('%', :q, '%')))
    """)
    Page<LibBookCopy> search(
        @Param("q") String q,
        @Param("status") String status,
        @Param("circulationType") String circulationType,
        Pageable pageable
    );
}
