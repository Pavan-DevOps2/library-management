package com.library.management.repository;

import com.library.management.entity.LibStockAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LibStockAuditRepository extends JpaRepository<LibStockAudit, Long> {
    List<LibStockAudit> findAllByOrderByStartedAtDesc();
}
