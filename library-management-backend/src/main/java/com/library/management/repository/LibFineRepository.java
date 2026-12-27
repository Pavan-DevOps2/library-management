package com.library.management.repository;

import com.library.management.entity.LibFine;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface LibFineRepository extends JpaRepository<LibFine, Long> {
    List<LibFine> findByMemberIdOrderByCreatedAtDesc(Long memberId);

    @Query("""
        SELECT COALESCE(SUM(f.assessedAmount - f.paidAmount - f.waivedAmount), 0)
        FROM LibFine f
        WHERE f.member.id = :memberId AND f.status IN ('UNPAID', 'PARTIAL')
    """)
    BigDecimal sumUnpaidByMemberId(@Param("memberId") Long memberId);

    @Query("""
        SELECT COALESCE(SUM(f.assessedAmount - f.paidAmount - f.waivedAmount), 0)
        FROM LibFine f
        WHERE f.status IN ('UNPAID', 'PARTIAL')
    """)
    BigDecimal sumTotalUnpaid();

    @Query("""
        SELECT COALESCE(SUM(f.paidAmount), 0)
        FROM LibFine f
    """)
    BigDecimal sumTotalCollected();

    @Query("""
        SELECT f FROM LibFine f
        WHERE (:status IS NULL OR f.status = :status)
          AND (:q IS NULL OR LOWER(f.fineNo) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(f.member.memberCode) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(f.member.fullName) LIKE LOWER(CONCAT('%', :q, '%')))
    """)
    Page<LibFine> search(
        @Param("q") String q,
        @Param("status") String status,
        Pageable pageable
    );
}
