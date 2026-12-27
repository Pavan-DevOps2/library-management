package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "lib_stock_audit_scans", uniqueConstraints = {
    @UniqueConstraint(name = "uk_lib_audit_copy", columnNames = {"audit_id", "copy_id"})
})
@Getter
@Setter
public class LibStockAuditScan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "audit_id", nullable = false)
    private LibStockAudit audit;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "copy_id", nullable = false)
    private LibBookCopy copy;

    @Column(nullable = false)
    private LocalDateTime scannedAt = LocalDateTime.now();

    @Column(length = 80)
    private String scannedBy;
}
