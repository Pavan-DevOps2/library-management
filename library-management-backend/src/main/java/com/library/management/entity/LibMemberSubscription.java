package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "lib_member_subscriptions",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_lib_sub_receipt", columnNames = "receipt_no")
    },
    indexes = {
        @Index(name = "idx_lib_sub_member_valid", columnList = "member_id, status, valid_to")
    }
)
@Getter
@Setter
public class LibMemberSubscription {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "receipt_no", nullable = false, length = 48)
    private String receiptNo;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private LibMember member;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private LibFeePlan plan;

    @Column(name = "valid_from", nullable = false)
    private LocalDate validFrom;

    @Column(name = "valid_to", nullable = false)
    private LocalDate validTo;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amountPaid = BigDecimal.ZERO;

    @Column(nullable = false, length = 24)
    private String paymentMode = "CASH";

    @Column(length = 80)
    private String referenceNo;

    @Column(nullable = false, length = 24)
    private String status = "ACTIVE"; // ACTIVE | EXPIRED | CANCELLED

    @Column(length = 80)
    private String collectedBy;

    @Column(nullable = false)
    private LocalDateTime collectedAt = LocalDateTime.now();
}
