package com.library.management.repository;

import com.library.management.entity.LibMemberSubscription;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface LibMemberSubscriptionRepository extends JpaRepository<LibMemberSubscription, Long> {
    List<LibMemberSubscription> findByMemberIdOrderByValidToDescIdDesc(Long memberId);
    Page<LibMemberSubscription> findAllByOrderByCollectedAtDescIdDesc(Pageable pageable);

    @Query("""
        SELECT s FROM LibMemberSubscription s
        WHERE s.member.id = :memberId
          AND s.status = 'ACTIVE'
          AND s.validFrom <= :today
          AND s.validTo >= :today
        ORDER BY s.validTo DESC
    """)
    List<LibMemberSubscription> findActiveValidOn(@Param("memberId") Long memberId, @Param("today") LocalDate today);

    Optional<LibMemberSubscription> findFirstByMemberIdAndStatusOrderByValidToDesc(Long memberId, String status);

    @Query("""
        SELECT COALESCE(SUM(s.amountPaid), 0)
        FROM LibMemberSubscription s
        WHERE s.status <> 'CANCELLED'
    """)
    BigDecimal sumTotalCollected();
}
