package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "lib_book_copies",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_lib_copy_accession", columnNames = "accession_no"),
        @UniqueConstraint(name = "uk_lib_copy_barcode", columnNames = "barcode")
    },
    indexes = {
        @Index(name = "idx_lib_copy_title_status", columnList = "title_id, status")
    }
)
@Getter
@Setter
public class LibBookCopy {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "title_id", nullable = false)
    private LibBookTitle title;

    @Column(name = "accession_no", nullable = false, length = 48)
    private String accessionNo;

    @Column(nullable = false, length = 64)
    private String barcode;

    @Column(length = 80)
    private String rackLocation;

    @Column(length = 160)
    private String vendorName;

    @Column(length = 64)
    private String invoiceNo;

    @Column(precision = 10, scale = 2)
    private BigDecimal price = BigDecimal.ZERO;

    @Column(nullable = false, length = 24)
    private String circulationType = "LENDABLE"; // LENDABLE | REFERENCE_ONLY

    @Column(nullable = false, length = 24)
    private String conditionStatus = "GOOD"; // GOOD | FAIR | DAMAGED | BINDING

    @Column(nullable = false, length = 24)
    private String status = "AVAILABLE"; // AVAILABLE | ISSUED | RESERVED | LOST | WEEDED

    @Column(length = 255)
    private String notes;

    @Version
    private Long version;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
