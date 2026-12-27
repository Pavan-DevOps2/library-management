package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "lib_fee_plans", uniqueConstraints = {
    @UniqueConstraint(name = "uk_lib_fee_plan_code", columnNames = "code")
})
@Getter
@Setter
public class LibFeePlan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 48)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 24)
    private String feeType; // CAUTION_DEPOSIT | SUBSCRIPTION | BOOK_BANK

    @Column(length = 32)
    private String categoryCode; // null = applies to any category

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    private Integer durationDays; // null for one-time deposit

    @Column(nullable = false)
    private boolean refundable = false;

    @Column(nullable = false)
    private boolean blocksCirculation = true;

    @Column(nullable = false)
    private boolean active = true;
}
