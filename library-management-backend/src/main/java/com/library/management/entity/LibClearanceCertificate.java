package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "lib_clearance_certificates",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_lib_clearance_no", columnNames = "certificate_no")
    }
)
@Getter
@Setter
public class LibClearanceCertificate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "certificate_no", nullable = false, length = 48)
    private String certificateNo;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private LibMember member;

    @Column(nullable = false)
    private LocalDateTime issuedAt = LocalDateTime.now();

    @Column(length = 80)
    private String issuedBy;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal refundedDepositAmount = BigDecimal.ZERO;

    @Column(length = 255)
    private String remarks;
}
