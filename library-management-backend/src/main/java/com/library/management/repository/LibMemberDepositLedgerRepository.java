package com.library.management.repository;

import com.library.management.entity.LibMemberDepositLedger;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface LibMemberDepositLedgerRepository extends JpaRepository<LibMemberDepositLedger, Long> {
    Optional<LibMemberDepositLedger> findFirstByMemberIdOrderByIdDesc(Long memberId);
    List<LibMemberDepositLedger> findByMemberIdOrderByCreatedAtDescIdDesc(Long memberId);
    Page<LibMemberDepositLedger> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @Query("""
        SELECT COALESCE(SUM(l.amount), 0)
        FROM LibMemberDepositLedger l
        WHERE l.entryType IN ('DEPOSIT_COLLECTED', 'ADVANCE_TOPUP')
    """)
    BigDecimal sumTotalCollected();

    @Query("""
        SELECT COALESCE(SUM(l.amount), 0)
        FROM LibMemberDepositLedger l
        WHERE l.entryType = 'DEPOSIT_REFUNDED'
    """)
    BigDecimal sumTotalRefunded();

    @Query("""
        SELECT COALESCE(SUM(
            CASE
                WHEN l.entryType IN ('DEPOSIT_COLLECTED', 'ADVANCE_TOPUP') THEN l.amount
                WHEN l.entryType IN ('FINE_DEDUCTED', 'DEPOSIT_REFUNDED') THEN -l.amount
                ELSE 0
            END
        ), 0)
        FROM LibMemberDepositLedger l
        WHERE l.member.id = :memberId
    """)
    BigDecimal getBalanceByMemberId(@Param("memberId") Long memberId);
}
