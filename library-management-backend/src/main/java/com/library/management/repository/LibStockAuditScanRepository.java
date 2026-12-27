package com.library.management.repository;

import com.library.management.entity.LibStockAuditScan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LibStockAuditScanRepository extends JpaRepository<LibStockAuditScan, Long> {
    boolean existsByAuditIdAndCopyId(Long auditId, Long copyId);
    long countByAuditId(Long auditId);
    List<LibStockAuditScan> findByAuditIdOrderByScannedAtDesc(Long auditId);
}
