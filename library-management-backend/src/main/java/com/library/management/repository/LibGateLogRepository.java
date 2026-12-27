package com.library.management.repository;

import com.library.management.entity.LibGateLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LibGateLogRepository extends JpaRepository<LibGateLog, Long> {
    Optional<LibGateLog> findFirstByMemberIdAndExitAtIsNullOrderByEntryAtDesc(Long memberId);
    long countByExitAtIsNull();
    Page<LibGateLog> findAllByOrderByEntryAtDesc(Pageable pageable);
}
