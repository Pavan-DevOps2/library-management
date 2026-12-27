package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "lib_member_categories", uniqueConstraints = {
    @UniqueConstraint(name = "uk_lib_member_cat_code", columnNames = "code")
})
@Getter
@Setter
public class LibMemberCategory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false)
    private int maxBooks = 3;

    @Column(nullable = false)
    private int loanDays = 14;

    @Column(nullable = false)
    private int maxRenewals = 1;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal dailyFineAmount = new BigDecimal("2.00");

    @Column(nullable = false)
    private int graceDays = 1;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal maxFineCap = new BigDecimal("500.00");

    @Column(nullable = false)
    private boolean active = true;
}
