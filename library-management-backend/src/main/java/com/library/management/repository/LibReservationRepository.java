package com.library.management.repository;

import com.library.management.entity.LibReservation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface LibReservationRepository extends JpaRepository<LibReservation, Long> {
    Optional<LibReservation> findFirstByTitleIdAndStatusOrderByRequestedAtAsc(Long titleId, String status);
    boolean existsByTitleIdAndMemberIdAndStatusIn(Long titleId, Long memberId, List<String> statuses);
    List<LibReservation> findByMemberIdOrderByRequestedAtDesc(Long memberId);
    Page<LibReservation> findByStatusOrderByRequestedAtAsc(String status, Pageable pageable);
    List<LibReservation> findByStatusAndHoldExpiresAtBefore(String status, LocalDateTime now);
    long countByStatusIn(List<String> statuses);
}
