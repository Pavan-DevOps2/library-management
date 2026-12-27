package com.library.management.repository;

import com.library.management.entity.LibCirculationTxn;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface LibCirculationTxnRepository extends JpaRepository<LibCirculationTxn, Long> {
    Optional<LibCirculationTxn> findByCopyIdAndStatus(Long copyId, String status);
    long countByMemberIdAndStatus(Long memberId, String status);
    List<LibCirculationTxn> findByMemberIdAndStatusOrderByDueDateAsc(Long memberId, String status);
    Page<LibCirculationTxn> findByMemberIdOrderByIssuedAtDesc(Long memberId, Pageable pageable);

    @Query("""
        SELECT t FROM LibCirculationTxn t
        WHERE (:status IS NULL OR t.status = :status)
          AND (:overdueOnly = false OR (t.status = 'ISSUED' AND t.dueDate < :today))
          AND (:q IS NULL OR LOWER(t.txnNo) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(t.member.memberCode) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(t.member.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(t.copy.accessionNo) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(t.copy.title.title) LIKE LOWER(CONCAT('%', :q, '%')))
    """)
    Page<LibCirculationTxn> search(
        @Param("q") String q,
        @Param("status") String status,
        @Param("overdueOnly") boolean overdueOnly,
        @Param("today") LocalDate today,
        Pageable pageable
    );

    long countByStatus(String status);
    long countByStatusAndDueDateBefore(String status, LocalDate date);
}
