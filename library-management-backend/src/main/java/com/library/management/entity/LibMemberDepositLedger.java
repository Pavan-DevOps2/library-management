package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "lib_member_deposit_ledger",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_lib_dep_entry_no", columnNames = "entry_no")
    },
    indexes = {
        @Index(name = "idx_lib_dep_member_created", columnList = "member_id, created_at")
    }
)
@Getter
@Setter
public class LibMemberDepositLedger {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entry_no", nullable = false, length = 48)
    private String entryNo;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private LibMember member;

    @Column(nullable = false, length = 32)
    private String entryType; // DEPOSIT_COLLECTED | ADVANCE_TOPUP | FINE_DEDUCTED | DEPOSIT_REFUNDED

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal balanceAfter = BigDecimal.ZERO;

    @Column(nullable = false, length = 24)
    private String paymentMode = "CASH"; // CASH | UPI | CARD | BANK_TRANSFER | ADJUSTMENT

    @Column(length = 80)
    private String referenceNo;

    @Column(length = 48)
    private String receiptNo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fine_id")
    private LibFine fine;

    @Column(length = 255)
    private String remarks;

    @Column(length = 80)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
