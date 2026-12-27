package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "lib_circulation_txns",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_lib_txn_no", columnNames = "txn_no")
    },
    indexes = {
        @Index(name = "idx_lib_txn_member_status", columnList = "member_id, status"),
        @Index(name = "idx_lib_txn_copy_status", columnList = "copy_id, status"),
        @Index(name = "idx_lib_txn_due", columnList = "status, due_date")
    }
)
@Getter
@Setter
public class LibCirculationTxn {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "txn_no", nullable = false, length = 48)
    private String txnNo;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "copy_id", nullable = false)
    private LibBookCopy copy;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private LibMember member;

    @Column(nullable = false)
    private LocalDateTime issuedAt = LocalDateTime.now();

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    private LocalDateTime returnedAt;

    @Column(nullable = false)
    private int renewalCount = 0;

    @Column(nullable = false, length = 24)
    private String status = "ISSUED"; // ISSUED | RETURNED | LOST_SETTLED

    @Column(length = 80)
    private String issuedBy;

    @Column(length = 80)
    private String returnedTo;

    @Column(length = 255)
    private String remarks;
}
