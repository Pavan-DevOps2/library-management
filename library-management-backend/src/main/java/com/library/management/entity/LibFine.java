package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "lib_fines",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_lib_fine_no", columnNames = "fine_no")
    },
    indexes = {
        @Index(name = "idx_lib_fine_member_status", columnList = "member_id, status")
    }
)
@Getter
@Setter
public class LibFine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "fine_no", nullable = false, length = 48)
    private String fineNo;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "txn_id", nullable = false)
    private LibCirculationTxn txn;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private LibMember member;

    @Column(nullable = false, length = 24)
    private String fineType = "OVERDUE"; // OVERDUE | DAMAGE | LOST

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal assessedAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal waivedAmount = BigDecimal.ZERO;

    @Column(length = 255)
    private String waiveReason;

    @Column(length = 80)
    private String waivedBy;

    @Column(nullable = false, length = 24)
    private String status = "UNPAID"; // UNPAID | PARTIAL | PAID | WAIVED

    @Column(length = 48)
    private String receiptNo;

    @Column(length = 24)
    private String paymentMode; // CASH | UPI | CARD | DEPOSIT_ADJUSTMENT

    private LocalDateTime settledAt;

    @Column(length = 80)
    private String settledBy;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
