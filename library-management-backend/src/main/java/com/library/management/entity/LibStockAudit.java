package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "lib_stock_audits")
@Getter
@Setter
public class LibStockAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 160)
    private String auditName;

    @Column(nullable = false)
    private LocalDateTime startedAt = LocalDateTime.now();

    private LocalDateTime closedAt;

    @Column(length = 80)
    private String startedBy;

    @Column(nullable = false, length = 24)
    private String status = "OPEN"; // OPEN | CLOSED

    private int totalExpected;
    private int totalFound;
    private int totalMissing;
}
