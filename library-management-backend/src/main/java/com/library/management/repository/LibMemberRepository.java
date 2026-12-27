package com.library.management.repository;

import com.library.management.entity.LibMember;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LibMemberRepository extends JpaRepository<LibMember, Long> {
    Optional<LibMember> findByMemberCodeIgnoreCase(String memberCode);
    Optional<LibMember> findByBarcodeIgnoreCase(String barcode);
    Optional<LibMember> findByUserId(Long userId);

    @Query("SELECT m FROM LibMember m WHERE UPPER(m.memberCode) = UPPER(:code) OR UPPER(m.barcode) = UPPER(:code)")
    Optional<LibMember> findByMemberCodeOrBarcode(@Param("code") String code);

    @Query("""
        SELECT m FROM LibMember m
        WHERE (:status IS NULL OR m.status = :status)
          AND (:categoryCode IS NULL OR m.category.code = :categoryCode)
          AND (:batchYear IS NULL OR m.batchYear = :batchYear)
          AND (:q IS NULL OR LOWER(m.memberCode) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(m.barcode) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(m.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(m.department, '')) LIKE LOWER(CONCAT('%', :q, '%')))
    """)
    Page<LibMember> search(
        @Param("q") String q,
        @Param("categoryCode") String categoryCode,
        @Param("batchYear") String batchYear,
        @Param("status") String status,
        Pageable pageable
    );

    List<LibMember> findByBatchYearAndStatus(String batchYear, String status);
    long countByStatus(String status);
}
